ALTER TABLE numbering_schemes ADD COLUMN electronic_invoice boolean NOT NULL DEFAULT true;
ALTER TABLE commercial_documents ADD COLUMN collection_bank_id uuid;
ALTER TABLE fiscal_connections DROP CONSTRAINT fiscal_connections_provider_check;
ALTER TABLE fiscal_connections ADD CHECK (provider IN ('AEAT','B2B','VERIFACTI'));
ALTER TABLE verifactu_settings ADD COLUMN fiscal_provider varchar(12) NOT NULL DEFAULT 'AEAT'
    CHECK (fiscal_provider IN ('AEAT','B2B','VERIFACTI'));
ALTER TABLE verifactu_settings ADD COLUMN fiscal_start date;
ALTER TABLE verifactu_settings ADD COLUMN fiscal_auto boolean NOT NULL DEFAULT true;
ALTER TABLE verifactu_settings ADD COLUMN fiscal_vies boolean NOT NULL DEFAULT false;

CREATE TABLE collection_banks (
 company_id uuid NOT NULL, id uuid NOT NULL, label varchar(80) NOT NULL,
 iban varchar(34) NOT NULL, main boolean NOT NULL, PRIMARY KEY(company_id,id),
 UNIQUE(company_id,iban)
);
CREATE UNIQUE INDEX one_main_bank ON collection_banks(company_id) WHERE main;
CREATE TABLE invoice_routes (
 document_id uuid PRIMARY KEY REFERENCES commercial_documents(id),
 company_id uuid NOT NULL, provider varchar(12) NOT NULL, environment varchar(20) NOT NULL,
 issuer varchar(20) NOT NULL, bank_label varchar(80), bank_iban varchar(34),
 actor varchar(100), payload text, state varchar(32) NOT NULL,
 attempts int NOT NULL DEFAULT 0, remote_id varchar(120), message varchar(500) NOT NULL DEFAULT '',
 response_cipher text, created_at timestamptz NOT NULL DEFAULT now(),
 updated_at timestamptz NOT NULL DEFAULT now(), next_try timestamptz
);
CREATE INDEX invoice_queue ON invoice_routes(next_try) WHERE next_try IS NOT NULL;
CREATE INDEX invoice_routes_company ON invoice_routes(company_id,provider,state);
CREATE TABLE invoice_route_history (
 id bigserial PRIMARY KEY, document_id uuid NOT NULL, company_id uuid NOT NULL,
 state varchar(32) NOT NULL, message varchar(500), at_time timestamptz DEFAULT now()
);
CREATE INDEX route_history_doc ON invoice_route_history(company_id,document_id,id);
CREATE FUNCTION track_invoice_route() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 INSERT INTO invoice_route_history(document_id,company_id,state,message)
 VALUES(NEW.document_id,NEW.company_id,NEW.state,NEW.message);
 RETURN NULL;
END $$;
CREATE TRIGGER invoice_route_change AFTER INSERT OR UPDATE OF state,message ON invoice_routes
 FOR EACH ROW EXECUTE FUNCTION track_invoice_route();

CREATE FUNCTION protect_fiscal_route() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.fiscal_provider <> OLD.fiscal_provider OR NEW.environment <> OLD.environment OR NEW.issuer_tax_id <> OLD.issuer_tax_id THEN
   IF EXISTS(SELECT FROM invoice_routes WHERE company_id=OLD.company_id AND state NOT IN ('DIRECT','ACCEPTED','REJECTED'))
      OR EXISTS(SELECT FROM verifactu_records WHERE company_id=OLD.company_id AND state IN ('PENDING','SENT')) THEN
     RAISE EXCEPTION 'Quedan registros fiscales sin resolver';
   END IF;
   UPDATE fiscal_connections SET enabled=false WHERE company_id=OLD.company_id;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER protect_route BEFORE UPDATE OF fiscal_provider,environment,issuer_tax_id ON verifactu_settings
 FOR EACH ROW EXECUTE FUNCTION protect_fiscal_route();
