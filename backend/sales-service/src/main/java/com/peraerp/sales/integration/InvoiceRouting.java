package com.peraerp.sales.integration;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.verifactu.domain.*;
import com.peraerp.sales.mail.MailSecretCipher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.*;
import java.util.*;

@Service
public class InvoiceRouting {
    public record Bank(UUID id,String label,String iban,boolean main) {}
    public record Options(String provider,LocalDate start,boolean automatic,boolean vies,boolean enabled,
                          String environment,List<Bank> banks) {}
    public record Policy(String provider,LocalDate start,boolean automatic,boolean vies) {}
    public record Snapshot(String provider,String issuer,String environment,String bank,String iban,String state,String remote) {}
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    private final JdbcTemplate db;
    private final ProviderTransport transport;
    private final MailSecretCipher cipher;
    private final ObjectMapper json;

    InvoiceRouting(JdbcTemplate db,ProviderTransport transport,MailSecretCipher cipher,ObjectMapper json) {
        this.db=db; this.transport=transport; this.cipher=cipher; this.json=json;
    }

    public Options options(UUID company,boolean lock,boolean admin) {
        List<Bank> banks=db.query("SELECT id,label,iban,main FROM collection_banks WHERE company_id=? ORDER BY main DESC,label",
                (r,n)->new Bank(r.getObject(1,UUID.class),r.getString(2),admin?r.getString(3):"…"+r.getString(3).substring(r.getString(3).length()-4),r.getBoolean(4)),company);
        return db.query("""
                SELECT fiscal_provider,fiscal_start,fiscal_auto,fiscal_vies,enabled,environment FROM verifactu_settings
                WHERE company_id=?
                """+(lock?" FOR UPDATE":""),(r,n)->new Options(r.getString(1),r.getObject(2,LocalDate.class),r.getBoolean(3),
                r.getBoolean(4),r.getBoolean(5),r.getString(6),banks),company).stream().findFirst()
                .orElse(new Options("AEAT",null,true,false,false,"TEST",banks));
    }

    public void requireSettled(UUID id) {
        if (Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM invoice_routes WHERE company_id=? AND state NOT IN ('DIRECT','ACCEPTED','REJECTED'))
              OR EXISTS(SELECT FROM verifactu_records WHERE company_id=? AND state IN ('PENDING','SENT'))
            """,Boolean.class,id,id))) throw new BusinessRuleException("Resuelve los registros pendientes antes de cambiar de proveedor, NIF o entorno.");
    }

    @Transactional
    public Options save(UUID company, Policy p) {
        var current=options(company,true,true);
        if(p.provider()==null || !Set.of("B2B","VERIFACTI","AEAT").contains(p.provider()))
            throw new BusinessRuleException("Selecciona un proveedor válido.");
        if(!current.provider().equals(p.provider())) requireSettled(company);
        if(current.environment().equals("PRODUCTION") && (!p.provider().equals("AEAT") || !p.automatic()))
            throw new BusinessRuleException("En producción solo se admite la remisión automática directa a la AEAT.");
        if(db.update("UPDATE verifactu_settings SET fiscal_provider=?,fiscal_start=?,fiscal_auto=?,fiscal_vies=? WHERE company_id=?",
                p.provider(),p.start(),p.automatic(),p.vies(),company)==0)
            throw new BusinessRuleException("Guarda primero los datos fiscales de la empresa.");
        if (!current.automatic() && p.automatic()) {
            db.update("UPDATE invoice_routes SET next_try=now() WHERE company_id=? AND provider=? AND state='PENDING' AND attempts=0",
                    company,p.provider());
        }
        return options(company,false,true);
    }

    static String iban(String raw) {
        String value=raw==null?"":raw.replace(" ","").toUpperCase(Locale.ROOT);
        if(value.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}") && (!value.startsWith("ES") || value.matches("ES[0-9]{22}"))) {
            int rest=0;
            for(char c:(value.substring(4)+value.substring(0,4)).toCharArray())
                rest=(rest*(c<='9'?10:100)+Character.digit(c,36))%97;
            if(rest==1) return value;
        }
        throw new BusinessRuleException("Revisa el IBAN y sus dígitos de control.");
    }

    @Transactional
    public Options bank(UUID company,Bank b) {
        if(b.label()==null || b.label().isBlank() || b.label().length()>80 || b.label().chars().anyMatch(Character::isISOControl))
            throw new BusinessRuleException("Indica un nombre de banco válido.");
        String number=iban(b.iban());
        options(company,true,true);
        if(b.main()) db.update("UPDATE collection_banks SET main=false WHERE company_id=?",company);
        db.update("""
            INSERT INTO collection_banks(company_id,id,label,iban,main) VALUES(?,?,?,?,?)
            ON CONFLICT(company_id,iban) DO UPDATE SET label=excluded.label,main=excluded.main
            """,company,UUID.randomUUID(),b.label().trim(),number,b.main());
        return options(company,false,true);
    }

    public Options remove(UUID company,UUID bank) {
        db.update("DELETE FROM collection_banks WHERE company_id=? AND id=?",company,bank);
        return options(company,false,true);
    }

    public Snapshot snapshot(UUID company,UUID doc) {
        return db.query("""
            SELECT provider,issuer,environment,bank_label,bank_iban,state,remote_id FROM invoice_routes
            WHERE company_id=? AND document_id=?
            """,(r,n)->new Snapshot(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),
                r.getString(6),r.getString(7)),company,doc).stream().findFirst().orElse(null);
    }

    /** Si una factura completa chocaría con las simplificadas que ya tiene la serie ese año. Sirve para avisar antes de expedir. */
    public boolean rejectsFullInvoice(UUID company,UUID series,LocalDate date) {
        var opt=options(company,false,false);
        return opt.enabled() && (opt.start()==null || !date.isBefore(opt.start()))
                && Boolean.TRUE.equals(db.queryForObject(
                    "SELECT electronic_invoice FROM numbering_schemes WHERE company_id=? AND id=?",Boolean.class,company,series))
                && mixesKinds(company,series,date,false);
    }

    private boolean mixesKinds(UUID company,UUID series,LocalDate date,boolean simplified) {
        return Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT FROM commercial_documents WHERE company_id=? AND numbering_scheme_id=?
                    AND status<>'DRAFT' AND document_type='INVOICE' AND issue_date BETWEEN ? AND ?
                    AND (invoice_kind='F2')<>?)
                """,Boolean.class,company,series,date.withDayOfYear(1),date.withMonth(12).withDayOfMonth(31),simplified));
    }

    public boolean direct(CommercialDocument d,VerifactuSettings settings) {
        UUID company=d.getCompanyId();
        var opt=options(company,true,true);
        boolean series=d.getNumberingSchemeId()==null || Boolean.TRUE.equals(db.queryForObject(
                "SELECT electronic_invoice FROM numbering_schemes WHERE company_id=? AND id=?",Boolean.class,company,d.getNumberingSchemeId()));
        boolean production=settings.getEnvironment()==VerifactuEnvironment.PRODUCTION;
        boolean eligible=series && (opt.start()==null || !d.getIssueDate().isBefore(opt.start()));
        boolean direct=opt.provider().equals("AEAT");
        if(production && (!direct || !eligible || !opt.automatic()))
            throw new BusinessRuleException("Revisa serie, fecha y proveedor. En producción no se puede omitir el registro ni usar un proveedor de pruebas.");
        if(!eligible) return false;
        if (d.getType()==com.peraerp.sales.document.DocumentType.INVOICE && d.getNumberingSchemeId()!=null
                && mixesKinds(company,d.getNumberingSchemeId(),d.getIssueDate(),d.getInvoiceKind()==InvoiceKind.F2))
            throw new BusinessRuleException("Esta serie ya tiene facturas de otro tipo este año. Separa las completas y las simplificadas.");
        if(!direct && !production && !ProviderTransport.spanishId(settings.getIssuerTaxId()))
            throw new BusinessRuleException("Revisa el NIF del emisor antes de usar el proveedor de pruebas.");
        if(!opt.enabled() || !settings.getEnvironment().name().equals(opt.environment()))
            throw new BusinessRuleException("La configuración fiscal ha cambiado. Vuelve a abrir la factura.");
        Bank bank=d.getCollectionBankId()==null ? opt.banks().stream().filter(Bank::main).findFirst().orElse(null)
            : opt.banks().stream().filter(b->b.id().equals(d.getCollectionBankId())).findFirst()
                    .orElseThrow(()->new BusinessRuleException("El banco de cobro no está disponible en esta empresa."));
        if(bank!=null) d.selectBank(bank.id());
        if(!settings.getIssuerTaxId().equals(db.queryForObject(
                "SELECT issuer_tax_id FROM verifactu_settings WHERE company_id=?",String.class,company)))
            throw new BusinessRuleException("El emisor ha cambiado. Vuelve a abrir la factura.");
        if(d.getRectifiedDocumentId()!=null) {
            var original=snapshot(company,d.getRectifiedDocumentId());
            if(original!=null && (!opt.provider().equals(original.provider()) || !opt.environment().equals(original.environment()) || !settings.getIssuerTaxId().equals(original.issuer())))
                throw new BusinessRuleException("La rectificativa debe usar el mismo proveedor y entorno que la factura original.");
        }
        String payload=null;
        if(!direct) {
            if(!cipher.ready() || !Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT FROM fiscal_connections WHERE company_id=? AND provider=? AND enabled)",Boolean.class,company,opt.provider())))
                throw new BusinessRuleException("Configura y activa el proveedor seleccionado antes de emitir.");
            if(!d.getIssueDate().equals(LocalDate.now(settings.zone())))
                throw new BusinessRuleException("Para el proveedor de pruebas usa la fecha de hoy.");
            payload=cipher.encrypt(company,json.writeValueAsString(transport.payload(opt.provider(),d,settings)));
        }
        if(opt.vies() && d.getCustomerTaxIdentificationTypeSnapshot()==TaxIdentificationType.VAT_NUMBER
                && d.getInvoiceKind()!=InvoiceKind.F2 && d.getInvoiceKind()!=InvoiceKind.R5)
            transport.vies(d.getCustomerTaxCountrySnapshot(),d.getCustomerTaxIdSnapshot());
        em.flush(); // The route references the newly numbered invoice via JDBC.
        var auth=SecurityContextHolder.getContext().getAuthentication();
        db.update("""
            INSERT INTO invoice_routes(document_id,company_id,provider,environment,issuer,bank_label,bank_iban,
              actor,payload,state,next_try) VALUES(?,?,?,?,?,?,?,?,?,?,CASE WHEN ? THEN now() END)
            """,d.getId(),company,opt.provider(),opt.environment(),settings.getIssuerTaxId(),
            bank==null?null:bank.label(),bank==null?null:bank.iban(),auth==null?null:auth.getName(),payload,
            direct?"DIRECT":"PENDING",!direct && opt.automatic());
        return direct;
    }
}
