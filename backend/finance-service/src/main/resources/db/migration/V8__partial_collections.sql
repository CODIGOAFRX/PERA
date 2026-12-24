-- Cobros por partes: lo cobrado se separa en su propio recibo y el original se queda con el resto.
ALTER TABLE receipts ADD COLUMN partial_of_id UUID REFERENCES receipts(id);
-- Sigue habiendo como mucho un recibo principal en vigor por vencimiento; sus partes no cuentan.
DROP INDEX uk_receipt_live_due_date;
CREATE UNIQUE INDEX uk_receipt_live_due_date ON receipts(company_id, due_date_id)
    WHERE due_date_id IS NOT NULL AND status <> 'CANCELLED' AND partial_of_id IS NULL;

-- Entregas a cuenta en presupuestos, pedidos y albaranes, antes de que exista la factura.
CREATE TABLE customer_advances (
    id UUID PRIMARY KEY,
    company_id UUID NOT NULL,
    receipt_number VARCHAR(50) NOT NULL,
    document_id UUID NOT NULL,
    document_number_snapshot VARCHAR(80) NOT NULL,
    customer_id UUID NOT NULL,
    customer_name_snapshot VARCHAR(180) NOT NULL,
    currency_code VARCHAR(3) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    applied_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
    collection_date DATE NOT NULL,
    collection_method VARCHAR(30) NOT NULL,
    refund_date DATE,
    refund_reason VARCHAR(300),
    notes VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_advance_number UNIQUE (company_id, receipt_number),
    CONSTRAINT ck_advance_amount CHECK (amount > 0 AND applied_amount >= 0 AND applied_amount <= amount),
    CONSTRAINT ck_advance_refund CHECK (refund_date IS NULL OR refund_reason IS NOT NULL)
);
CREATE INDEX idx_advances_document ON customer_advances(company_id, document_id);
