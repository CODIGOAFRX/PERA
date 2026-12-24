package com.peraerp.sales.integration;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.sales.document.CommercialDocumentRepository;
import com.peraerp.sales.mail.MailSecretCipher;
import com.peraerp.sales.verifactu.domain.VerifactuEnvironment;
import com.peraerp.sales.verifactu.qr.VerifactuQrPayload;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;
import java.util.*;

@Service
public class FiscalQueue {
    private final JdbcTemplate db;
    private final TestIntegrationService connections;
    private final ProviderTransport transport;
    private final TransactionTemplate tx;
    private final MailSecretCipher cipher;
    private final ObjectMapper json;
    private final CommercialDocumentRepository documents;

    FiscalQueue(JdbcTemplate db,TestIntegrationService connections,ProviderTransport transport,
                PlatformTransactionManager manager,MailSecretCipher cipher,ObjectMapper json,CommercialDocumentRepository documents) {
        this.db=db; this.connections=connections; this.transport=transport; this.tx=new TransactionTemplate(manager);
        this.cipher=cipher; this.json=json; this.documents=documents;
    }

    private record Job(UUID company,UUID doc,String provider,String issuer,String payload,String remote,int attempt) {}
    private record Key(UUID company,UUID doc) {}

    private static final String ELIGIBLE="""
        FROM invoice_routes r JOIN verifactu_settings s ON r.company_id=s.company_id
        JOIN fiscal_connections c ON c.company_id=r.company_id AND c.provider=r.provider
        WHERE r.provider IN ('VERIFACTI','B2B') AND s.fiscal_provider=r.provider AND s.enabled AND c.enabled
          AND s.issuer_tax_id=r.issuer AND s.environment=r.environment AND r.environment='TEST'
          AND (r.state IN ('PENDING','RETRY','SUBMITTED') OR (r.state='REVIEW' AND r.remote_id IS NOT NULL))
        """;

    @org.springframework.beans.factory.annotation.Value("${pera.verifactu.remission.enabled:true}")
    private boolean enabled;

    @Scheduled(fixedDelayString="${pera.fiscal.poll-ms:15000}",initialDelay=20000)
    public void process() {
        if (!enabled) return;
        db.update("""
            UPDATE invoice_routes SET state='UNKNOWN',message='Proceso interrumpido. Revisar en el proveedor antes de intervenir.'
            WHERE state='SENDING' AND updated_at<now()-interval '10 minutes' AND remote_id IS NULL
            """);
        db.update("""
            UPDATE invoice_routes SET state='SUBMITTED',message='Consulta interrumpida',next_try=now()
            WHERE state='SENDING' AND updated_at<now()-interval '10 minutes' AND remote_id IS NOT NULL
            """);
        var due=db.query("SELECT r.company_id,r.document_id "+ELIGIBLE+
                " AND s.fiscal_auto AND r.next_try<=now() ORDER BY r.next_try LIMIT 20",
                (r,n)->new Key(r.getObject(1,UUID.class),r.getObject(2,UUID.class)));
        for(var item:due) {
            try { dispatch(item.company(),item.doc(),true); }
            catch(BusinessRuleException skipped) { /* Another worker or an administrator changed the route. */ }
            catch(RuntimeException failure) {
                org.slf4j.LoggerFactory.getLogger(FiscalQueue.class).error("Error en cola fiscal del documento {}",item.doc());
            }
        }
    }

    void dispatch(UUID company,UUID doc,boolean automatic) {
        var job=tx.execute(status -> {
            var row=db.query("SELECT r.provider,r.issuer,r.payload,r.remote_id,r.attempts "+ELIGIBLE+
                    " AND r.company_id=? AND r.document_id=? "+(automatic?" AND s.fiscal_auto AND r.next_try<=now() ":"")+
                    " FOR UPDATE OF r SKIP LOCKED",
                    (r,n)->new Job(company,doc,r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5)+1),
                    company,doc).stream().findFirst().orElseThrow(()->new BusinessRuleException(
                        "La remisión está pausada, en curso o ya resuelta. Comprueba el proveedor y el estado."));
            db.update("""
                UPDATE invoice_routes SET state='SENDING',next_try=NULL,attempts=attempts+1,updated_at=now(),message=?
                WHERE company_id=? AND document_id=?
                """,row.remote()==null?"Preparando el registro":"Consultando el estado",company,doc);
            return row;
        });
        boolean posting=false;
        try {
            var c=connections.connection(company,job.provider());
            if(c==null || !c.enabled()) throw new BusinessRuleException("Conexión desactivada.");
            String key=connections.secret(company,job.provider(),c).path("apiKey").asText();
            transport.verify(job.provider(),key,c.account(),job.issuer());
            JsonNode result;
            if(job.remote()!=null) result=transport.status(job.provider(),key,job.remote());
            else {
                var body=json.readTree(cipher.decrypt(company,job.payload()));
                posting=true;
                result=transport.send(job.provider(),key,c.account(),doc,body);
            }
            boolean b=job.provider().equals("B2B");
            String remote=result.path(b?"id":"uuid").asText("");
            if(job.remote()!=null && remote.isBlank()) remote=job.remote();
            if(b) Long.parseLong(remote); else UUID.fromString(remote);
            if(job.remote()!=null && !job.remote().equals(remote)) throw new IllegalStateException();
            String reported=result.path(b?"state":"estado").asText("");
            String state=classify(reported);
            if (b && result.hasNonNull("invoice_number")) {
                var expected=json.readTree(cipher.decrypt(company,job.payload())).path("tax_report").path("invoice_number");
                if (!expected.asText().equals(result.path("invoice_number").asText())) state="REVIEW";
            }
            String message=reported.matches("[a-zA-Z _-]{1,60}")?"Proveedor · "+reported:"Respuesta pendiente de revisión";
            if (state.equals("REVIEW")) message="Revisa el estado y los datos en el proveedor. " + message;
            String error=result.path("codigo_error").asText("");
            if(error.matches("[0-9]{1,10}")) message+=" · Código "+error;
            finish(job,state,remote,message,cipher.encrypt(company,json.writeValueAsString(result)),state.equals("SUBMITTED"));
        } catch(Exception failure) {
            if(posting && failure instanceof ProviderHttpException http && (http.rejected() || http.retryable())) {
                // El proveedor ha dicho que no: el alta no existe y la factura no queda en duda.
                String detail=http.detail().isBlank()?"":" · "+http.detail();
                if(http.rejected()) finish(job,"REJECTED",null,"El proveedor no ha admitido los datos (HTTP "+http.status()+")"+detail,null,false);
                else finish(job,"RETRY",null,"El proveedor no ha aceptado la petición (HTTP "+http.status()+"). Revisa la clave y la cuenta"+detail,null,http.status()==429);
            }
            else if(posting) finish(job,"UNKNOWN",null,"Alta sin confirmar. Consulta al proveedor antes de intervenir. No se repetirá.",null,false);
            else finish(job,job.remote()==null?"RETRY":"SUBMITTED",job.remote(),
                    failure instanceof BusinessRuleException?failure.getMessage():"No se pudo consultar la cuenta o el estado. Revisa la conexión.",
                    null,!(failure instanceof BusinessRuleException));
        }
    }

    public enum Outcome { FOUND, NOT_FOUND, REVIEWED, DISCARD }
    private static final String WITH_ERRORS="(aceptado|registered)[ _]+(con|with)[ _]+(errores|errors)";

    /**
     * Cierra a mano lo que PERA no puede saber por sí solo, después de mirarlo en el panel del proveedor. Sin esto,
     * un alta sin confirmar impedía para siempre cambiar de proveedor, de NIF o de entorno.
     */
    void resolve(UUID company,UUID doc,Outcome outcome,String remote,String actor) {
        String by=" · Revisado por "+(actor==null?"administración":actor);
        int changed=switch(outcome) {
            case FOUND -> {
                String provider=db.query("SELECT provider FROM invoice_routes WHERE company_id=? AND document_id=?",
                        (r,n)->r.getString(1),company,doc).stream().findFirst().orElse("");
                String id=remote==null?"":remote.trim();
                if(!(provider.equals("B2B")?id.matches("[0-9]{1,18}"):id.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")))
                    throw new BusinessRuleException("Copia el identificador del registro tal como aparece en el panel del proveedor.");
                yield db.update("""
                    UPDATE invoice_routes SET state='SUBMITTED',remote_id=?,message=?,attempts=0,next_try=now(),updated_at=now()
                    WHERE company_id=? AND document_id=? AND state IN ('UNKNOWN','REVIEW','SUBMITTED')
                      AND NOT EXISTS(SELECT FROM invoice_routes o WHERE o.company_id=invoice_routes.company_id
                        AND o.document_id<>invoice_routes.document_id AND o.remote_id=?)
                    """,id.toLowerCase(Locale.ROOT),"Encontrada en el proveedor. Falta consultar su estado"+by,company,doc,id.toLowerCase(Locale.ROOT));
            }
            case NOT_FOUND -> db.update("""
                    UPDATE invoice_routes SET state='RETRY',message=?,attempts=0,next_try=NULL,updated_at=now()
                    WHERE company_id=? AND document_id=? AND state='UNKNOWN' AND remote_id IS NULL
                    ""","No consta en el proveedor. Se puede volver a enviar"+by,company,doc);
            case REVIEWED -> db.update("""
                    UPDATE invoice_routes SET state='ACCEPTED',message=left(message || ?,500),next_try=NULL,updated_at=now()
                    WHERE company_id=? AND document_id=? AND state='REVIEW' AND message ~* ?
                    """,by,company,doc,WITH_ERRORS);
            case DISCARD -> db.update("""
                    UPDATE invoice_routes SET state='REJECTED',message=?,next_try=NULL,updated_at=now()
                    WHERE company_id=? AND document_id=? AND environment='TEST' AND remote_id IS NULL AND state IN ('PENDING','RETRY')
                    ""","Prueba descartada sin enviar"+by,company,doc);
        };
        if(changed==0) throw new BusinessRuleException("El estado de la factura ha cambiado o no admite esta acción. Actualiza y revisa.");
    }

    static String classify(String state) {
        return switch(state.toLowerCase(Locale.ROOT).replace(" ","_")) {
            case "correcto","registered" -> "ACCEPTED";
            case "incorrecto","rechazado","refused","error" -> "REJECTED";
            case "pendiente","new","processing","signed","sending","sent","acknowledged","deposited","clearing" -> "SUBMITTED";
            default -> "REVIEW";
        };
    }

    private void finish(Job job,String state,String remote,String message,String response,boolean again) {
        int delay=Math.min(900,30 << Math.min(5,job.attempt()-1));
        db.update("""
            UPDATE invoice_routes SET state=?,remote_id=coalesce(?,remote_id),message=?,response_cipher=coalesce(?,response_cipher),
              updated_at=now(),next_try=CASE WHEN ? THEN now()+make_interval(secs=>?) END
            WHERE company_id=? AND document_id=? AND state='SENDING' AND attempts=?
            """,state,remote,message,response,again && job.attempt()<10,delay,job.company(),job.doc(),job.attempt());
    }

    public Map<String,Object> info(UUID company,UUID doc) {
        var d=documents.findByIdAndCompanyId(doc,company).orElseThrow(()->new BusinessRuleException("Documento no encontrado."));
        var rows=db.queryForList("""
            SELECT provider,environment,issuer,bank_label,actor,state,remote_id,message,attempts,updated_at,next_try
            FROM invoice_routes WHERE company_id=? AND document_id=?
            """,company,doc);
        if(rows.isEmpty()) return Map.of("provider","NONE");
        var row=rows.getFirst();
        if("ACCEPTED".equals(row.get("state"))) row.put("qr",VerifactuQrPayload.of(
            VerifactuEnvironment.valueOf((String)row.get("environment")),(String)row.get("issuer"),
            d.getDocumentNumber(),d.getIssueDate(),d.getTotalAmount()));
        row.put("history",db.queryForList("""
            SELECT state,message,at_time FROM invoice_route_history WHERE company_id=? AND document_id=? ORDER BY id DESC LIMIT 50
            """,company,doc));
        return row;
    }
}
