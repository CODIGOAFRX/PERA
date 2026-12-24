package com.peraerp.sales.integration;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.verifactu.domain.*;
import com.peraerp.sales.verifactu.mapping.TaxBreakdownAggregator;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
class ProviderTransport {
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final TaxBreakdownAggregator taxes;
    private final B2bTestTransport b2b;

    ProviderTransport(ObjectMapper json,TaxBreakdownAggregator taxes,B2bTestTransport b2b) {
        this.json=json; this.taxes=taxes; this.b2b=b2b;
    }

    private JsonNode request(HttpRequest.Builder builder,Object body) throws Exception {
        var req=builder.timeout(Duration.ofSeconds(12)).header("Accept","application/json");
        if(body!=null) req.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        var response=client.send(req.build(),HttpResponse.BodyHandlers.ofInputStream());
        try(var stream=response.body()) {
            if(response.statusCode()/100!=2) throw new ProviderHttpException(response.statusCode(),reason(new String(stream.readNBytes(20000),java.nio.charset.StandardCharsets.UTF_8)));
            byte[] data=stream.readNBytes(2000001);
            if(data.length>2000000) throw new IOException("Respuesta demasiado grande");
            return json.readTree(data);
        }
    }

    /** Motivo que da el proveedor en su respuesta de error; vacío si no lo explica de forma legible. */
    String reason(String body) {
        try {
            var node=json.readTree(body);
            for(String field:List.of("error","message","mensaje","errors")) {
                var value=node.path(field);
                if(value.isString() && !value.asString().isBlank()) return value.asString();
                if(value.isObject() || value.isArray()) return value.toString();
            }
        } catch(RuntimeException unreadable) { /* No es JSON: basta con el código HTTP. */ }
        return "";
    }

    private HttpRequest.Builder verifacti(String key,String path) {
        return HttpRequest.newBuilder(URI.create("https://api.verifacti.com/verifactu/"+path)).header("Authorization","Bearer "+key);
    }

    void verify(String provider,String key,String account,String issuer) throws Exception {
        if(provider.equals("B2B")) { b2b.verify(key,account,issuer); return; }
        if(!provider.equals("VERIFACTI")) throw new BusinessRuleException("Proveedor desconocido.");
        checkHealth(request(verifacti(key,"health"),null),issuer);
    }

    static void checkHealth(JsonNode health,String issuer) {
        if(!"test".equalsIgnoreCase(health.path("entorno").asText()) || !"OK".equalsIgnoreCase(health.path("estado").asText())
                || issuer==null || issuer.isBlank() || !B2bTestTransport.normalize(issuer).equals(B2bTestTransport.normalize(health.path("nif").asText())))
            throw new BusinessRuleException("Verifacti requiere una clave de pruebas activa para el NIF de la empresa.");
    }

    JsonNode send(String provider,String key,String account,UUID doc,JsonNode payload) throws Exception {
        if(provider.equals("B2B")) {
            try { return b2b.request(key,"POST","accounts/"+account+"/tax_reports",payload).path("tax_report"); }
            catch(ProviderHttpException error) { throw new ProviderHttpException(error.status(),reason(error.detail())); }
        }
        return request(verifacti(key,"create").header("Idempotency-Key",doc.toString()),payload);
    }

    JsonNode status(String provider,String key,String remote) throws Exception {
        if(provider.equals("B2B")) return b2b.request(key,"GET","tax_reports/"+Long.parseLong(remote),null).path("tax_report");
        return request(verifacti(key,"status?uuid="+UUID.fromString(remote)),null);
    }

    void vies(String country,String vat) {
        String cc=B2bTestTransport.normalize(country);
        String id=B2bTestTransport.normalize(vat);
        if(cc.equals("GR")) cc="EL";
        if(id.startsWith(cc)) id=id.substring(cc.length());
        if(!cc.matches("[A-Z]{2}") || !id.matches("[A-Z0-9]{2,14}"))
            throw new BusinessRuleException("Revisa el país y el NIF-IVA del cliente.");
        JsonNode result;
        try {
            result=request(HttpRequest.newBuilder(URI.create("https://ec.europa.eu/taxation_customs/vies/rest-api/check-vat-number")),
                    Map.of("countryCode",cc,"vatNumber",id));
        } catch(Exception e) { throw new BusinessRuleException("VIES no está disponible. Inténtalo más tarde."); }
        if(!result.path("valid").isBoolean()) throw new BusinessRuleException("VIES no ha podido confirmar el número.");
        if(!result.path("valid").asBoolean()) throw new BusinessRuleException("VIES no reconoce el NIF-IVA del cliente.");
    }

    static boolean spanishId(String value) {
        String id=B2bTestTransport.normalize(value);
        if(id.matches("[XYZ][0-9]{7}[A-Z]")) id="XYZ".indexOf(id.charAt(0))+id.substring(1);
        if(id.matches("[0-9]{8}[A-Z]"))
            return "TRWAGMYFPDXBNJZSQVHLCKE".charAt(Integer.parseInt(id.substring(0,8))%23)==id.charAt(8);
        if(!id.matches("[ABCDEFGHJNPQRSUVW][0-9]{7}[0-9A-J]")) return false;
        int sum=0;
        for(int i=1;i<8;i++) {
            int v=(id.charAt(i)-'0')*(i%2==1?2:1);
            sum+=v/10+v%10;
        }
        int control=(10-sum%10)%10;
        return ("PQRSW".indexOf(id.charAt(0))<0 && id.charAt(8)=='0'+control)
            || ("ABEH".indexOf(id.charAt(0))<0 && id.charAt(8)=="JABCDEFGHI".charAt(control));
    }

    Map<String,Object> payload(String provider,CommercialDocument d,VerifactuSettings settings) {
        boolean b=provider.equals("B2B");
        if(!b && !provider.equals("VERIFACTI")) throw new BusinessRuleException("Proveedor desconocido.");
        var kind=d.getInvoiceKind();
        if(!"EUR".equals(d.getCurrency()) || !"EUR".equals(d.getBaseCurrency()) || kind==null ||
                (kind!=InvoiceKind.F1 && kind!=InvoiceKind.F2 && (b || d.getRectificationType()!=RectificationType.DIFFERENCES)))
            throw new BusinessRuleException("En pruebas usa F1 o F2 en EUR. Verifacti admite además rectificativas por diferencias.");
        var form=new LinkedHashMap<String,Object>();
        form.put(b?"invoice_number":"numero",d.getDocumentNumber());
        form.put(b?"invoice_date":"fecha_expedicion",b?d.getIssueDate().toString():DATE.format(d.getIssueDate()));
        form.put(b?"invoice_type_code":"tipo_factura",kind.code());
        form.put(b?"description":"descripcion","Factura "+d.getDocumentNumber());
        boolean simple=kind==InvoiceKind.F2 || kind==InvoiceKind.R5;
        if(!simple) {
            String tax=B2bTestTransport.normalize(d.getCustomerTaxIdSnapshot());
            var type=d.getCustomerTaxIdentificationTypeSnapshot();
            if(tax.isBlank() || d.getCustomerNameSnapshot()==null || d.getCustomerNameSnapshot().isBlank())
                throw new BusinessRuleException("Completa la identificación y el nombre del cliente.");
            form.put(b?"customer_party_name":"nombre",d.getCustomerNameSnapshot());
            if(type==null || type==TaxIdentificationType.NIF) {
                if(!spanishId(tax)) throw new BusinessRuleException("Revisa el NIF español del cliente y su dígito de control.");
                form.put(b?"customer_party_tax_id":"nif",tax);
                if(b) form.put("customer_party_country","es");
            } else {
                String country=B2bTestTransport.normalize(d.getCustomerTaxCountrySnapshot());
                if(!country.matches("[A-Z]{2}") || b && type!=TaxIdentificationType.VAT_NUMBER)
                    throw new BusinessRuleException("País o tipo de identificación no admitido por el proveedor.");
                if(b) {
                    form.put("customer_party_country",country.toLowerCase(Locale.ROOT));
                    form.put("customer_party_tax_id",tax);
                } else form.put("id_otro",Map.of("codigo_pais",country,"id_type",type.code(),"id",tax));
            }
        }
        if(b) {
            form.put("type","Verifactu"); form.put("currency","EUR"); form.put("coupon",simple);
            form.put("tax_amount",d.getTaxAmount()); form.put("tax_inclusive_amount",d.getTotalAmount());
        } else {
            form.put("serie",""); form.put("importe_total",d.getTotalAmount().toPlainString());
            if(d.getRectificationType()!=null) {
                form.put("tipo_rectificativa",d.getRectificationType().code());
                form.put("facturas_rectificadas",List.of(Map.of("serie","","numero",d.getRectifiedNumberSnapshot(),
                    "fecha_expedicion",DATE.format(d.getRectifiedIssueDateSnapshot()))));
            }
        }
        var fallback=Arrays.stream(OperationQualification.values())
                .filter(q->Objects.equals(q.code(),settings.getDefaultOperationQualification())).findFirst()
                .orElse(OperationQualification.SUBJECT_NOT_EXEMPT);
        var lines=new ArrayList<Map<String,Object>>();
        BigDecimal base=BigDecimal.ZERO,quota=BigDecimal.ZERO;
        for(var row:taxes.aggregate(d.getLines(),settings.getDefaultRegimeKey(),fallback)) {
            var line=new LinkedHashMap<String,Object>();
            base=base.add(row.taxableBase()); quota=quota.add(row.taxAmount());
            line.put(b?"taxable_base":"base_imponible",b?row.taxableBase():row.taxableBase().toPlainString());
            line.put(b?"special_regime_key":"clave_regimen",row.regimeKey());
            if(b) line.put("name","IVA");
            if(row.qualification().isExempt()) {
                line.put(b?"exemption_code":"operacion_exenta",row.exemptionCause().code());
                if(b) line.put("category","E");
            } else {
                var code=row.qualification().code();
                line.put(b?"non_exemption_code":"calificacion_operacion",code);
                if(code.equals("S1") || code.equals("S2")) {
                    if(b) line.put("category",code.equals("S2")?"AE":row.taxRate().signum()==0?"Z":"S");
                    line.put(b?"percent":"tipo_impositivo",b?row.taxRate():row.taxRate().toPlainString());
                    line.put(b?"tax_amount":"cuota_repercutida",b?row.taxAmount():row.taxAmount().toPlainString());
                } else if(b) throw new BusinessRuleException("Operación no sujeta pendiente de homologar en B2Brouter.");
            }
            lines.add(line);
        }
        if(lines.isEmpty() || quota.compareTo(d.getTaxAmount())!=0 || base.add(quota).compareTo(d.getTotalAmount())!=0)
            throw new BusinessRuleException("El desglose fiscal no coincide con los importes de la factura.");
        form.put(b?"tax_breakdowns":"lineas",lines);
        return b?Map.of("tax_report",form):form;
    }
}
