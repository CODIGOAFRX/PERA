package com.peraerp.sales.integration;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.sales.document.*;
import com.peraerp.sales.verifactu.domain.*;
import com.peraerp.sales.mail.MailSecretCipher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=${PERA_TEST_DB_URL:jdbc:postgresql://localhost:15432/pera_sales}",
        "spring.datasource.username=${PERA_TEST_DB_USER:pera}",
        "spring.datasource.password=${PERA_TEST_DB_PASSWORD}",
        "pera.internal.service-key=internal-test-only-not-for-deployments",
        "pera.jwt.secret=pera-local-development-secret-2026-minimum-32-bytes",
        "pera.verifactu.software.developer-tax-id=89890001K",
        "pera.mail.encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "pera.verifactu.software.installation-number=TEST-LOCAL",
        "pera.verifactu.software.developer-name=PERA TEST",
        "pera.verifactu.remission.enabled=false"
})
@EnabledIfEnvironmentVariable(named="PERA_TEST_DB_PASSWORD",matches=".+")
@Transactional
class InvoiceRoutingTest {
    @Autowired com.peraerp.sales.verifactu.VerifactuIssuanceService issuance;
    @Autowired InvoiceRouting routing;
    @Autowired FiscalQueue queue;
    @Autowired MailSecretCipher cipher;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired VerifactuSettingsRepository settings;
    @Autowired CommercialDocumentRepository documents;
    @Autowired com.peraerp.sales.numbering.NumberingSchemeRepository schemes;
    @MockitoSpyBean ProviderTransport transport;
    private final UUID tenant=UUID.randomUUID();
    private final String nif="89890001K";

    private CommercialDocument invoice() {
        var d=new CommercialDocument(tenant,"FAC-123",DocumentType.INVOICE,UUID.randomUUID(),
                "C1","Cliente",LocalDate.now(java.time.ZoneId.of("Europe/Madrid")),null,"EUR",null,null,null);
        d.addLine(new DocumentLine(null,null,"Producto",new BigDecimal("2"),new BigDecimal("27.95"),BigDecimal.ZERO,new BigDecimal("21")));
        d.recalculate(new DocumentAmountsCalculator());
        d.applyCurrencySnapshot("EUR",BigDecimal.ONE,d.getIssueDate(),"TEST");
        d.applyCustomerTaxSnapshot("12345678Z",TaxIdentificationType.NIF,"ES");
        d.classify(InvoiceKind.F1,null,null,null,null);
        d.confirm();
        return documents.save(d);
    }

    private VerifactuSettings configure(String provider) throws Exception {
        var cfg=new VerifactuSettings(tenant,nif,"Demo","PERA","01","1",nif);
        cfg.configure(true,VerifactuMode.VERIFACTU,VerifactuEnvironment.TEST,nif,"Demo","01","S1","Europe/Madrid");
        settings.saveAndFlush(cfg);
        routing.save(tenant,new InvoiceRouting.Policy(provider,null,false,false));
        String secret=cipher.encrypt(tenant,mapper.writeValueAsString(Map.of("provider",provider,"apiKey","test_fake")));
        db.update("INSERT INTO fiscal_connections(company_id,provider,account,secret_cipher,enabled) VALUES(?,?,?,?,true)",tenant,provider,"test",secret);
        doNothing().when(transport).verify(anyString(),anyString(),anyString(),anyString());
        return cfg;
    }

    @Test void manualSubmissionIsOnceOnlyAndStatusKeepsBank() throws Exception {
        var cfg=configure("VERIFACTI");
        var bank=routing.bank(tenant,new InvoiceRouting.Bank(null,"Cobros","ES91 2100 0418 4502 0005 1332",true)).banks().getFirst();
        assertThat(routing.options(tenant,false,false).banks().getFirst().iban()).isEqualTo("…1332");
        assertThat(routing.options(UUID.randomUUID(),false,true).banks()).isEmpty();
        var d=invoice();
        assertThat(routing.direct(d,cfg)).isFalse();
        routing.remove(tenant,bank.id());
        assertThat(queue.info(tenant,d.getId())).containsEntry("bank_label","Cobros").containsEntry("state","PENDING").containsEntry("next_try",null);
        assertThatThrownBy(()->routing.requireSettled(tenant)).isInstanceOf(BusinessRuleException.class);
        String remote=UUID.randomUUID().toString();
        doReturn(mapper.valueToTree(Map.of("uuid",remote,"estado","Pendiente"))).when(transport).send(any(),any(),any(),any(),any());
        doReturn(mapper.valueToTree(Map.of("uuid",remote,"estado","Correcto"))).when(transport).status(any(),any(),any());
        queue.dispatch(tenant,d.getId(),false);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","SUBMITTED").doesNotContainKey("qr");
        queue.dispatch(tenant,d.getId(),false);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","ACCEPTED").containsKey("qr");
        verify(transport,times(1)).send(any(),any(),any(),any(),any());
        routing.requireSettled(tenant);
    }

    @Test void uncertainPostDoesNotRetryAndAmountsAreRounded() throws Exception {
        var cfg=configure("B2B");
        var d=invoice();
        var report=mapper.valueToTree(transport.payload("B2B",d,cfg)).path("tax_report");
        assertThat(report.path("tax_amount").decimalValue()).isEqualByComparingTo("11.74");
        assertThat(report.path("tax_inclusive_amount").decimalValue()).isEqualByComparingTo("67.64");
        assertThat(routing.direct(d,cfg)).isFalse();
        doThrow(new java.io.IOException()).when(transport).send(any(),any(),any(),any(),any());
        queue.dispatch(tenant,d.getId(),false);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","UNKNOWN").containsEntry("next_try",null);
        assertThatThrownBy(()->queue.dispatch(tenant,d.getId(),false)).isInstanceOf(BusinessRuleException.class);
        verify(transport,times(1)).send(any(),any(),any(),any(),any());
    }

    private CommercialDocument failedPost(java.io.IOException failure) throws Exception {
        var cfg=configure("VERIFACTI");
        var d=invoice();
        assertThat(routing.direct(d,cfg)).isFalse();
        doThrow(failure).when(transport).send(any(),any(),any(),any(),any());
        queue.dispatch(tenant,d.getId(),false);
        return d;
    }

    @Test void aClearRejectionDoesNotBlockTheCompany() throws Exception {
        var d=failedPost(new ProviderHttpException(400,"Serie no válida"));
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","REJECTED")
                .extractingByKey("message").asString().contains("400","Serie no válida");
        routing.requireSettled(tenant);
    }

    @Test void aWrongKeyCanBeFixedAndSentAgain() throws Exception {
        var d=failedPost(new ProviderHttpException(401,""));
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","RETRY").containsEntry("next_try",null);
        doReturn(mapper.valueToTree(Map.of("uuid",UUID.randomUUID().toString(),"estado","Correcto"))).when(transport).send(any(),any(),any(),any(),any());
        queue.dispatch(tenant,d.getId(),false);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","ACCEPTED");
    }

    @Test void serverErrorsAndDuplicatesStayUncertainUntilSomeoneChecks() throws Exception {
        assertThat(new ProviderHttpException(400,"La factura ya existe").rejected()).isFalse();
        var d=failedPost(new ProviderHttpException(503,""));
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","UNKNOWN").containsEntry("next_try",null);
        assertThatThrownBy(()->queue.resolve(tenant,d.getId(),FiscalQueue.Outcome.FOUND,"no-es-un-id","raul")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(()->queue.resolve(UUID.randomUUID(),d.getId(),FiscalQueue.Outcome.NOT_FOUND,null,"raul")).isInstanceOf(BusinessRuleException.class);
        String remote=UUID.randomUUID().toString();
        queue.resolve(tenant,d.getId(),FiscalQueue.Outcome.FOUND,remote,"raul");
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","SUBMITTED").containsEntry("remote_id",remote)
                .extractingByKey("message").asString().contains("raul");
        doReturn(mapper.valueToTree(Map.of("uuid",remote,"estado","Aceptado con errores"))).when(transport).status(any(),any(),any());
        queue.dispatch(tenant,d.getId(),false);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","REVIEW");
        queue.resolve(tenant,d.getId(),FiscalQueue.Outcome.REVIEWED,null,"raul");
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","ACCEPTED");
        routing.requireSettled(tenant);
        verify(transport,times(1)).send(any(),any(),any(),any(),any());
    }

    @Test void anUnsentTestCanBeDiscarded() throws Exception {
        var cfg=configure("VERIFACTI");
        var d=invoice();
        routing.direct(d,cfg);
        assertThatThrownBy(()->queue.resolve(tenant,d.getId(),FiscalQueue.Outcome.NOT_FOUND,null,"raul")).isInstanceOf(BusinessRuleException.class);
        queue.resolve(tenant,d.getId(),FiscalQueue.Outcome.DISCARD,null,"raul");
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","REJECTED");
        routing.requireSettled(tenant);
    }

    @Test void rejectsInvalidBankAndProductionOrMismatchedKeys() {
        assertThatThrownBy(()->InvoiceRouting.iban("ES00 2100 0418 4502 0005 1332")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(()->ProviderTransport.checkHealth(mapper.valueToTree(
                Map.of("nif",nif,"estado","OK","entorno","prod")),nif)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(()->ProviderTransport.checkHealth(mapper.valueToTree(
                Map.of("nif","12345678Z","estado","OK","entorno","test")),nif)).isInstanceOf(BusinessRuleException.class);
        assertThat(FiscalQueue.classify("registered_with_errors")).isEqualTo("REVIEW");
        assertThat(FiscalQueue.classify("Aceptado con errores")).isEqualTo("REVIEW");
    }

    @Test void automaticB2bSubmission() throws Exception {
        var cfg=configure("B2B");
        routing.save(tenant,new InvoiceRouting.Policy("B2B",null,true,false));
        var d=invoice();
        assertThat(routing.direct(d,cfg)).isFalse();
        doReturn(mapper.valueToTree(Map.of("id",42,"state","registered"))).when(transport).send(any(),any(),any(),any(),any());
        queue.dispatch(tenant,d.getId(),true);
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","ACCEPTED").containsKey("qr");
        assertThatThrownBy(()->queue.dispatch(tenant,d.getId(),true)).isInstanceOf(BusinessRuleException.class);
    }

    @Test void warnsBeforeIssuingFullInvoicesInASimplifiedSeries() throws Exception {
        var series=schemes.saveAndFlush(new com.peraerp.sales.numbering.NumberingScheme(tenant,"TIQ","Tiques",DocumentType.INVOICE,
                "T","{seq}",com.peraerp.sales.numbering.NumberingResetPeriod.YEARLY,1,true,true));
        var d=invoice();
        documents.flush();
        String kind="UPDATE commercial_documents SET numbering_scheme_id=?,invoice_kind=? WHERE id=?";
        db.update(kind,series.getId(),"F2",d.getId());
        assertThat(routing.rejectsFullInvoice(tenant,series.getId(),d.getIssueDate())).isFalse();
        configure("AEAT");
        assertThat(routing.rejectsFullInvoice(tenant,series.getId(),d.getIssueDate())).isTrue();
        assertThat(routing.rejectsFullInvoice(tenant,series.getId(),d.getIssueDate().plusYears(1))).isFalse();
        db.update(kind,series.getId(),"F1",d.getId());
        assertThat(routing.rejectsFullInvoice(tenant,series.getId(),d.getIssueDate())).isFalse();
    }

    @Test void simplifiedInvoiceCreatesPendingTestRecordWithoutRecipient() throws Exception {
        configure("AEAT");
        var d=new CommercialDocument(tenant,"TEST-000001",DocumentType.INVOICE,UUID.randomUUID(),
                "C1","Cliente sin NIF",LocalDate.now(java.time.ZoneId.of("Europe/Madrid")),null,"EUR",null,null,null);
        d.addLine(new DocumentLine(null,null,"Servicio",BigDecimal.ONE,new BigDecimal("100"),BigDecimal.ZERO,new BigDecimal("21")));
        d.recalculate(new DocumentAmountsCalculator());
        d.classify(InvoiceKind.F2,null,null,null,null);
        d.confirm();
        var record=issuance.recordIssuance(documents.save(d)).orElseThrow();
        assertThat(record.getState()).isEqualTo(VerifactuState.PENDING);
        assertThat(record.getPayloadXml()).contains("<sf:TipoFactura>F2", "<sf:ImporteTotal>121.00").doesNotContain("Destinatarios");
        var route=routing.snapshot(tenant,d.getId());
        var qr=com.peraerp.sales.verifactu.qr.VerifactuQrPayload.of(VerifactuEnvironment.valueOf(route.environment()),route.issuer(),
                d.getDocumentNumber(),d.getIssueDate(),d.getTotalAmount());
        assertThat(qr).startsWith("https://prewww2.aeat.es/").contains("numserie=TEST-000001","importe=121.00");
    }

    @Test void producerOverrideOnlyAppliesToTests() {
        var cfg=new VerifactuSettings(tenant,nif,"Demo","PERA","01","1","default");
        cfg.useTestIssuer(true);
        assertThat(cfg.producerName("Productor")).isEqualTo("Demo");
        assertThat(cfg.producerTaxId("default")).isEqualTo(nif);
        cfg.configure(true,VerifactuMode.VERIFACTU,VerifactuEnvironment.PRODUCTION,nif,"Demo","01","S1","Europe/Madrid");
        assertThat(cfg.producerTaxId("default")).isEqualTo("default");
        assertThat(cfg.producerName("Productor")).isEqualTo("Productor");
        assertThatThrownBy(()->cfg.useTestIssuer(true)).isInstanceOf(BusinessRuleException.class);
    }

    @Test void directAndDateGate() throws Exception {
        var cfg=configure("AEAT");
        var d=invoice();
        routing.save(tenant,new InvoiceRouting.Policy("AEAT",d.getIssueDate().plusDays(1),false,false));
        assertThat(routing.direct(d,cfg)).isFalse();
        assertThat(routing.snapshot(tenant,d.getId())).isNull();
        routing.save(tenant,new InvoiceRouting.Policy("AEAT",d.getIssueDate(),false,false));
        assertThat(routing.direct(d,cfg)).isTrue();
        assertThat(queue.info(tenant,d.getId())).containsEntry("state","DIRECT");
    }
}
