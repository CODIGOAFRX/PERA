package com.peraerp.sales.print;

import com.peraerp.sales.numbering.NumberingScheme;
import com.peraerp.sales.numbering.NumberingSchemeRepository;
import com.peraerp.sales.numbering.SeriesOptions;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import com.peraerp.sales.config.CurrentCompanyProvider;
import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.document.CommercialDocumentRepository;
import com.peraerp.sales.document.DocumentLine;
import com.peraerp.sales.verifactu.domain.VerifactuEnvironment;
import com.peraerp.sales.verifactu.domain.VerifactuRecord;
import com.peraerp.sales.verifactu.domain.VerifactuRecordRepository;
import com.peraerp.sales.verifactu.domain.VerifactuRecordType;
import com.peraerp.sales.verifactu.domain.VerifactuSettings;
import com.peraerp.sales.verifactu.domain.VerifactuSettingsRepository;
import com.peraerp.sales.verifactu.qr.VerifactuQrPayload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Reúne lo que se imprime en una factura y produce el PDF.
 *
 * <p>Separado del renderizador a propósito: aquí está de dónde sale cada dato y allí cómo se
 * dibuja. Cambiar la maqueta no debería obligar a tocar consultas, ni al revés.</p>
 */
@Service
public class InvoicePdfService {

    private static final String ADDRESS_NOTICE =
            "Domicilio pendiente: el documento no contiene una dirección del cliente.";

    @org.springframework.beans.factory.annotation.Autowired
    private com.peraerp.sales.integration.InvoiceRouting routing;
    private final CommercialDocumentRepository documents;
    private final VerifactuRecordRepository records;
    private final VerifactuSettingsRepository settings;
    private final HttpCompanyProfileClient companyProfile;
    private final HttpPaymentMethodClient paymentMethods;
    private final InvoicePdfRenderer renderer;
    private final CurrentCompanyProvider companyProvider;
    private final NumberingSchemeRepository schemes;

    public InvoicePdfService(CommercialDocumentRepository documents, VerifactuRecordRepository records,
                             VerifactuSettingsRepository settings, HttpCompanyProfileClient companyProfile,
                             HttpPaymentMethodClient paymentMethods, InvoicePdfRenderer renderer,
                             CurrentCompanyProvider companyProvider, NumberingSchemeRepository schemes) {
        this.documents = documents;
        this.records = records;
        this.settings = settings;
        this.companyProfile = companyProfile;
        this.paymentMethods = paymentMethods;
        this.renderer = renderer;
        this.companyProvider = companyProvider;
        this.schemes = schemes;
    }

    @Transactional(readOnly = true)
    public InvoicePdf render(UUID documentId) { return prepare(documentId); }

    /** Called inside the sales transaction; preparation failures must not mark issuance rollback-only. */
    public InvoicePdf prepare(UUID documentId) {
        UUID companyId = companyProvider.requireCompanyId();
        CommercialDocument invoice = documents.findByIdAndCompanyId(documentId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Documento", documentId));
        if (invoice.getType() == com.peraerp.sales.document.DocumentType.WORK_ORDER) {
            throw new BusinessRuleException("Los partes de trabajo se imprimen desde Operaciones.");
        }
        SeriesOptions series = seriesOptions(invoice);

        Optional<VerifactuSettings> configuration = settings.findByCompanyId(companyId);
        CompanyProfile company = companyProfile.profile();
        var route=routing==null?null:routing.snapshot(companyId,invoice.getId());
        String notes=invoice.getNotes();
        if(route!=null && route.iban()!=null)
            notes="Banco de cobro: "+route.bank()+" · "+route.iban()+(notes==null?"":" · "+notes);
        InvoicePdfContent content = new InvoicePdfContent(
                issuer(company, configuration.orElse(null), route==null?null:route.issuer()),
                recipient(invoice),
                invoice.getInvoiceKind()==com.peraerp.sales.verifactu.domain.InvoiceKind.F2 ? "Factura simplificada" : title(invoice.getType()),
                invoice.getDocumentNumber(),
                invoice.getIssueDate(),
                invoice.getType() == com.peraerp.sales.document.DocumentType.QUOTE ? invoice.getQuoteValidUntil() : invoice.getDueDate(),
                invoice.getInvoiceKind() == null ? null : invoice.getInvoiceKind().code(),
                invoice.getRectifiedNumberSnapshot(),
                invoice.getRectifiedIssueDateSnapshot(),
                invoice.getCurrency(),
                lines(invoice),
                taxes(invoice),
                invoice.getNetAmount(),
                invoice.getTaxAmount(),
                invoice.getTotalAmount(),
                paymentMethods.nameOf(invoice.getPaymentMethodId()),
                notes,
                invoice.getType().isInvoice() ? verifactu(invoice, companyId, configuration.orElse(null),route) : null,
                companyProfile.logo(),
                // Una factura siempre va valorada: sin importes no sería una factura.
                series.priced() || invoice.getType().isInvoice(),
                series.footerText(),
                series.printCopies());

        return new InvoicePdf(title(invoice.getType()).replace(' ', '-') + "-" + invoice.getDocumentNumber().replaceAll("[^A-Za-z0-9._-]", "-") + ".pdf", renderer.render(content));
    }

    private static String title(com.peraerp.sales.document.DocumentType type) {
        return switch (type) {
            case RECTIFYING_INVOICE -> "Factura rectificativa";
            case QUOTE -> "Presupuesto";
            case SALES_ORDER -> "Pedido";
            case DELIVERY_NOTE -> "Albarán";
            default -> "Factura";
        };
    }

    /** Documento de una serie interna: no se manda al cliente. */
    public boolean internal(CommercialDocument document) {
        return seriesOptions(document).internal();
    }

    /** Opciones de la serie del documento (o de la predeterminada de su tipo); sin serie, las de siempre. */
    private SeriesOptions seriesOptions(CommercialDocument document) {
        java.util.Optional<NumberingScheme> scheme = document.getNumberingSchemeId() == null ? java.util.Optional.empty()
                : schemes.findByIdAndCompanyId(document.getNumberingSchemeId(), document.getCompanyId());
        if (scheme.isEmpty()) {
            scheme = schemes.findByCompanyIdAndDocumentTypeAndDefaultSchemeTrueAndActiveTrue(document.getCompanyId(), document.getType());
        }
        return scheme.map(NumberingScheme::options).orElse(SeriesOptions.defaults());
    }

    /**
     * La razón social y el NIF salen de la configuración Veri*Factu cuando existe, porque es la
     * identidad con la que la empresa se declara ante la AEAT y tiene que coincidir con la de la
     * factura. Si no está configurada se cae al nombre visible de la empresa, que al menos permite
     * emitir.
     */
    private InvoicePdfContent.Issuer issuer(CompanyProfile company, VerifactuSettings configuration, String originalTaxId) {
        String legalName = configuration == null || isBlank(configuration.getIssuerLegalName())
                ? company.displayName() : configuration.getIssuerLegalName();
        String taxId = originalTaxId != null ? originalTaxId : configuration == null ? null : configuration.getIssuerTaxId();
        return new InvoicePdfContent.Issuer(legalName, taxId, company.addressLine1(), company.addressLine2(),
                company.postalCode(), company.city(), company.region(), company.phone(),
                company.preferredEmail(), company.website());
    }

    private InvoicePdfContent.Recipient recipient(CommercialDocument invoice) {
        if (invoice.getInvoiceKind()==com.peraerp.sales.verifactu.domain.InvoiceKind.F2
                || invoice.getInvoiceKind()==com.peraerp.sales.verifactu.domain.InvoiceKind.R5)
            return new InvoicePdfContent.Recipient("Consumidor final",null,null,null);
        return new InvoicePdfContent.Recipient(invoice.getCustomerNameSnapshot(),
                invoice.getCustomerTaxIdSnapshot(), invoice.getCustomerCodeSnapshot(), isBlank(invoice.getCustomerAddressSnapshot()) ? ADDRESS_NOTICE : invoice.getCustomerAddressSnapshot());
    }

    private List<InvoicePdfContent.Line> lines(CommercialDocument invoice) {
        List<InvoicePdfContent.Line> printable = new ArrayList<>();
        String source = null;
        for (DocumentLine line : invoice.getLines()) {
            if (line.getSourceLabel() != null && !line.getSourceLabel().equals(source)) {
                source = line.getSourceLabel();
                printable.add(InvoicePdfContent.Line.heading(source));
            }
            printable.add(new InvoicePdfContent.Line(line.getLineOrder(), line.getProductCodeSnapshot(),
                    line.getDescription(), line.getQuantity(), line.getUnitPrice(),
                    line.getDiscountPercentage(), line.getTaxPercentage(), line.getNetAmount()));
        }
        return printable;
    }

    /**
     * Desglose por tipo de IVA para el pie de la factura.
     *
     * <p>No reutiliza el agregador del registro Veri*Factu: aquel agrupa además por régimen y
     * calificación, que no se imprimen, y forzar que coincidan acabaría cambiando uno para arreglar
     * el otro. Los importes vienen ya calculados de la factura; aquí solo se suman.</p>
     */
    private List<InvoicePdfContent.TaxRow> taxes(CommercialDocument invoice) {
        Map<BigDecimal, BigDecimal[]> byRate = new LinkedHashMap<>();
        for (DocumentLine line : invoice.getLines()) {
            BigDecimal rate = line.getTaxPercentage() == null ? BigDecimal.ZERO : line.getTaxPercentage();
            BigDecimal[] sums = byRate.computeIfAbsent(rate.stripTrailingZeros(),
                    key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            sums[0] = sums[0].add(zeroIfNull(line.getNetAmount()));
            sums[1] = sums[1].add(zeroIfNull(line.getTaxAmount()));
        }
        List<InvoicePdfContent.TaxRow> rows = new ArrayList<>();
        List<BigDecimal> bases = com.peraerp.sales.document.MonetaryRounding.distribute(
                byRate.values().stream().map(sums -> sums[0]).toList());
        List<BigDecimal> taxes = com.peraerp.sales.document.MonetaryRounding.distribute(
                byRate.values().stream().map(sums -> sums[1]).toList());
        int index = 0;
        for (BigDecimal rate : byRate.keySet()) {
            rows.add(new InvoicePdfContent.TaxRow(rate, bases.get(index), taxes.get(index)));
            index++;
        }
        return rows;
    }

    /**
     * El bloque de cotejo solo se imprime si la factura generó registro. Poner el QR y la leyenda
     * en una factura que no lo generó sería afirmar algo que no ha pasado.
     */
    private InvoicePdfContent.Verifactu verifactu(CommercialDocument invoice, UUID companyId,
                                                  VerifactuSettings configuration,com.peraerp.sales.integration.InvoiceRouting.Snapshot route) {
        if(route!=null && !route.provider().equals("AEAT")) {
            if(!"ACCEPTED".equals(route.state()))
                throw new BusinessRuleException("Comprueba la aceptación del proveedor antes de imprimir o enviar la factura.");
            var env=VerifactuEnvironment.valueOf(route.environment());
            return new InvoicePdfContent.Verifactu(VerifactuQrPayload.of(env,route.issuer(),invoice.getDocumentNumber(),
                    invoice.getIssueDate(),invoice.getTotalAmount()),route.provider()+" "+route.remote(),env.qrValidationUrl());
        }
        if (route==null && (configuration == null || !configuration.isEnabled())) {
            return null;
        }
        VerifactuRecord record = records
                .findByCompanyIdAndDocumentIdOrderBySequenceNumberAsc(companyId, invoice.getId()).stream()
                .filter(item -> item.getRecordType() == VerifactuRecordType.ALTA)
                .findFirst()
                .orElse(null);
        if (record == null) {
            return null;
        }
        VerifactuEnvironment environment = route==null?configuration.getEnvironment():VerifactuEnvironment.valueOf(route.environment());
        String payload = VerifactuQrPayload.of(environment, record.getIssuerTaxId(),
                record.getInvoiceNumber(), record.getInvoiceDate(), record.getTotalAmount());
        return new InvoicePdfContent.Verifactu(payload, record.getFingerprint(),
                environment.qrValidationUrl());
    }

    /** El nombre del fichero acaba en el disco del cliente: nada de barras ni de espacios raros. */
    private static String fileName(String documentNumber) {
        String safe = documentNumber == null ? "factura" : documentNumber.replaceAll("[^A-Za-z0-9._-]", "-");
        return "Factura-" + safe + ".pdf";
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** El PDF y el nombre con el que se descarga. */
    public record InvoicePdf(String fileName, byte[] bytes) {
    }
}
