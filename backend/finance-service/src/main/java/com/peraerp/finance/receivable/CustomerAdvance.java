package com.peraerp.finance.receivable;

import com.peraerp.finance.receivable.SalesDocumentClient.SalesDocument;
import com.peraerp.platform.domain.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Entrega a cuenta de un documento que todavía no es factura. Se descuenta al facturarlo. */
@Entity
@Table(name = "customer_advances")
public class CustomerAdvance extends CompanyScopedEntity {
    @Column(name = "receipt_number", nullable = false, length = 50, updatable = false) private String receiptNumber;
    @Column(name = "document_id", nullable = false, updatable = false) private UUID documentId;
    @Column(name = "document_number_snapshot", nullable = false, length = 80, updatable = false) private String documentNumber;
    @Column(name = "customer_id", nullable = false, updatable = false) private UUID customerId;
    @Column(name = "customer_name_snapshot", nullable = false, length = 180, updatable = false) private String customerName;
    @Column(name = "currency_code", nullable = false, length = 3, updatable = false) private String currencyCode;
    @Column(nullable = false, precision = 19, scale = 4, updatable = false) private BigDecimal amount;
    @Column(name = "applied_amount", nullable = false, precision = 19, scale = 4) private BigDecimal appliedAmount = BigDecimal.ZERO;
    @Column(name = "collection_date", nullable = false, updatable = false) private LocalDate collectionDate;
    @Enumerated(EnumType.STRING)
    @Column(name = "collection_method", nullable = false, length = 30, updatable = false) private CollectionMethod collectionMethod;
    @Column(name = "refund_date") private LocalDate refundDate;
    @Column(name = "refund_reason", length = 300) private String refundReason;
    @Column(length = 500, updatable = false) private String notes;

    protected CustomerAdvance() {}

    public CustomerAdvance(UUID companyId, String receiptNumber, SalesDocument document, BigDecimal amount,
                           LocalDate collectionDate, CollectionMethod method, String notes) {
        super(companyId);
        this.receiptNumber = receiptNumber;
        this.documentId = document.id();
        this.documentNumber = document.number();
        this.customerId = document.customerId();
        this.customerName = document.customerName();
        this.currencyCode = document.currency();
        this.amount = amount;
        this.collectionDate = collectionDate;
        this.collectionMethod = method;
        this.notes = notes;
    }

    /** Lo que queda por descontar en una factura. */
    public BigDecimal available() { return refundDate != null ? BigDecimal.ZERO : amount.subtract(appliedAmount); }

    public void apply(BigDecimal value) {
        if (value.signum() <= 0 || value.compareTo(available()) > 0) throw new IllegalStateException("La entrega a cuenta no tiene ese importe disponible.");
        appliedAmount = appliedAmount.add(value);
    }

    public void refund(LocalDate date, String reason) {
        if (refundDate != null) throw new IllegalStateException("La entrega a cuenta ya está devuelta.");
        if (appliedAmount.signum() != 0) throw new IllegalStateException("La entrega ya está descontada en una factura. Devuelve su recibo.");
        if (date.isBefore(collectionDate)) throw new IllegalStateException("La devolución no puede ser anterior al cobro.");
        refundDate = date;
        refundReason = reason;
    }

    public String getReceiptNumber() { return receiptNumber; }
    public UUID getDocumentId() { return documentId; }
    public String getDocumentNumber() { return documentNumber; }
    public String getCustomerName() { return customerName; }
    public String getCurrencyCode() { return currencyCode; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getCollectionDate() { return collectionDate; }
    public CollectionMethod getCollectionMethod() { return collectionMethod; }
    public LocalDate getRefundDate() { return refundDate; }
    public String getNotes() { return notes; }
}
