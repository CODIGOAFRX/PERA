-- Facturación automática: calendarios de facturación, cómo se agrupan los albaranes de cada cliente y el rastro
-- de cada albarán hasta su factura.

-- Referencia libre para separar facturas dentro de un cliente: obra, proyecto, tienda, vehículo...
ALTER TABLE commercial_documents
    ADD COLUMN billing_reference VARCHAR(120),
    ADD COLUMN converted_to_id UUID REFERENCES commercial_documents(id);
CREATE INDEX ix_commercial_documents_converted ON commercial_documents (converted_to_id);

-- Hasta ahora la conversión era uno a uno: el destino se deduce del documento que apunta a su origen.
UPDATE commercial_documents source SET converted_to_id = target.id
FROM commercial_documents target
WHERE target.source_document_id = source.id AND target.company_id = source.company_id AND source.status = 'CONVERTED';

-- Una factura de varios albaranes dice de cuál viene cada línea.
ALTER TABLE document_lines ADD COLUMN source_label VARCHAR(260);

CREATE TABLE billing_calendars (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    name VARCHAR(80) NOT NULL,
    week_days VARCHAR(20) NOT NULL DEFAULT '',   -- 1 lunes ... 7 domingo
    month_days VARCHAR(100) NOT NULL DEFAULT '', -- 1 ... 31; el 31 vale como fin de mes
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_billing_calendar_days CHECK ((week_days = '') <> (month_days = ''))
);
CREATE UNIQUE INDEX uk_billing_calendar_name ON billing_calendars (company_id, lower(name));

-- Norma de facturación del cliente. Sin fila: sin calendario y una factura por albarán, como siempre.
CREATE TABLE customer_billing_rules (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    calendar_id UUID REFERENCES billing_calendars(id),
    grouping_mode VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_customer_billing_rule UNIQUE (company_id, customer_id),
    CONSTRAINT ck_customer_billing_grouping CHECK (grouping_mode IN ('CUSTOMER', 'REFERENCE', 'DOCUMENT'))
);
