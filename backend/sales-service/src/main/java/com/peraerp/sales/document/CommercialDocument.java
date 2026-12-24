package com.peraerp.sales.document;

import com.peraerp.platform.domain.CompanyScopedEntity;
import com.peraerp.sales.verifactu.domain.InvoiceKind;
import com.peraerp.sales.verifactu.domain.RectificationType;
import com.peraerp.sales.verifactu.domain.TaxIdentificationType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "commercial_documents", uniqueConstraints = @UniqueConstraint(name = "uk_document_number", columnNames = {"company_id", "document_type", "document_number"}))
public class CommercialDocument extends CompanyScopedEntity {
    @Column(name = "document_number", nullable = false, length = 80)
    private String documentNumber;
    @Enumerated(EnumType.STRING) @Column(name = "document_type", nullable = false, length = 30)
    private DocumentType type;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private DocumentStatus status = DocumentStatus.DRAFT;
    @Enumerated(EnumType.STRING) @Column(name = "invoice_kind", length = 2)
    private InvoiceKind invoiceKind;
    @Enumerated(EnumType.STRING) @Column(name = "rectification_type", length = 12)
    private RectificationType rectificationType;
    @Column(name = "rectified_document_id")
    private UUID rectifiedDocumentId;
    @Column(name = "rectified_number_snapshot", length = 80)
    private String rectifiedNumberSnapshot;
    @Column(name = "rectified_issue_date_snapshot")
    private LocalDate rectifiedIssueDateSnapshot;
    @Column(name = "customer_id", nullable = false)
    private UUID customerId;
    @Column(name = "customer_code_snapshot", nullable = false, length = 60)
    private String customerCodeSnapshot;
    @Column(name = "customer_name_snapshot", nullable = false, length = 180)
    private String customerNameSnapshot;
    @Column(name = "customer_tax_id_snapshot", length = 30)
    private String customerTaxIdSnapshot;
    @Enumerated(EnumType.STRING) @Column(name = "customer_tax_identification_type_snapshot", length = 20)
    private TaxIdentificationType customerTaxIdentificationTypeSnapshot;
    @Column(name = "customer_tax_country_snapshot", length = 2)
    private String customerTaxCountrySnapshot;
    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;
    @Column(name = "due_date")
    private LocalDate dueDate;
    @Column(nullable = false, length = 3)
    private String currency = "EUR";
    @Column(name = "base_currency", nullable = false, length = 3)
    private String baseCurrency = "EUR";
    @Column(name = "exchange_rate", nullable = false, precision = 19, scale = 10)
    private BigDecimal exchangeRate = BigDecimal.ONE;
    @Column(name = "exchange_rate_date", nullable = false)
    private LocalDate exchangeRateDate;
    @Column(name = "exchange_rate_source", nullable = false, length = 120)
    private String exchangeRateSource = "IDENTITY";
    @Column(name = "source_document_id")
    private UUID sourceDocumentId;
    @Column(name = "payment_method_id")
    private UUID paymentMethodId;
    @Enumerated(EnumType.STRING) @Column(name = "quote_status", length = 30)
    private QuoteStatus quoteStatus;
    @Column(name = "quote_valid_until")
    private LocalDate quoteValidUntil;
    @Column(name = "quote_decided_at")
    private Instant quoteDecidedAt;
    @Column(name = "quote_rejection_reason", length = 500)
    private String quoteRejectionReason;
    @Enumerated(EnumType.STRING) @Column(name = "payment_status", nullable = false, length = 30)
    private PaymentStatus paymentStatus = PaymentStatus.NOT_APPLICABLE;
    @Column(name = "net_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal netAmount = BigDecimal.ZERO;
    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;
    @Column(name = "base_net_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseNetAmount = BigDecimal.ZERO;
    @Column(name = "base_tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseTaxAmount = BigDecimal.ZERO;
    @Column(name = "base_total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseTotalAmount = BigDecimal.ZERO;
    @Column(columnDefinition = "text")
    private String notes;
    /** Comercial del documento: se toma del cliente y no es dato fiscal, así que se puede cambiar. */
    @Column(name = "salesperson_id")
    private UUID salespersonId;
    @Column(name = "salesperson_name", length = 160)
    private String salespersonName;
    /** Serie con la que se hizo (numeración y comportamiento). Nula en los antiguos. */
    @Column(name = "numbering_scheme_id")
    private UUID numberingSchemeId;
    @Column(name="collection_bank_id")
    private UUID collectionBankId;
    /** Obra, proyecto, tienda...: separa facturas dentro de un cliente. */
    @Column(name = "billing_reference", length = 120)
    private String billingReference;
    /** Documento en el que se convirtió. Varios albaranes pueden acabar en la misma factura. */
    @Column(name = "converted_to_id")
    private UUID convertedToId;
    public String getBillingReference() { return billingReference; }
    public UUID getConvertedToId() { return convertedToId; }
    public void assignBillingReference(String reference) {
        requireModifiable();
        billingReference = reference == null || reference.isBlank() ? null : reference.trim();
    }
    public UUID getCollectionBankId() { return collectionBankId; }
    public void selectBank(UUID bank) { collectionBankId=bank; }
    @OneToMany(mappedBy = "document", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineOrder ASC")
    private List<DocumentLine> lines = new ArrayList<>();

    @Column(name = "customer_email_snapshot", length = 254)
    private String customerEmailSnapshot;
    @Column(name = "customer_address_snapshot", length = 600)
    private String customerAddressSnapshot;
    public String getCustomerEmailSnapshot() { return customerEmailSnapshot; }
    public String getCustomerAddressSnapshot() { return customerAddressSnapshot; }
    public void applyCustomerContactSnapshot(String email, String address) {
        customerEmailSnapshot = email;
        customerAddressSnapshot = address;
    }
    protected CommercialDocument() {}

    public CommercialDocument(UUID companyId, String documentNumber, DocumentType type, UUID customerId,
                              String customerCodeSnapshot, String customerNameSnapshot, LocalDate issueDate,
                              LocalDate dueDate, String currency, UUID sourceDocumentId, UUID paymentMethodId,
                              String notes) {
        super(companyId); this.documentNumber=documentNumber; this.type=type; this.customerId=customerId;
        this.customerCodeSnapshot=customerCodeSnapshot; this.customerNameSnapshot=customerNameSnapshot;
        this.issueDate=issueDate; this.dueDate=dueDate; this.currency=currency == null ? "EUR" : currency;
        this.baseCurrency = this.currency; this.exchangeRateDate = issueDate;
        this.sourceDocumentId=sourceDocumentId; this.paymentMethodId=paymentMethodId; this.notes=notes;
        this.paymentStatus = type.isInvoice() ? PaymentStatus.PENDING : PaymentStatus.NOT_APPLICABLE;
        if (type == DocumentType.INVOICE) {
            // Una factura ordinaria es completa salvo que se clasifique explícitamente como
            // simplificada. Una rectificativa no tiene valor por defecto razonable: el motivo
            // (R1..R5) lo decide quien la emite.
            this.invoiceKind = InvoiceKind.F1;
        }
        if (type == DocumentType.QUOTE) {
            this.quoteStatus = QuoteStatus.DRAFT;
            this.quoteValidUntil = issueDate.plusDays(30);
        }
    }

    public void addLine(DocumentLine line) {
        requireModifiable();
        line.attachTo(this, lines.size() + 1); lines.add(line);
    }
    public void recalculate(DocumentAmountsCalculator calculator) {
        requireModifiable();
        lines.forEach(line -> line.recalculate(calculator));
        netAmount = MonetaryRounding.round(lines.stream().map(DocumentLine::getNetAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        taxAmount = MonetaryRounding.round(lines.stream().map(DocumentLine::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        totalAmount = netAmount.add(taxAmount);
        recalculateBaseAmounts();
    }
    public void applyCurrencySnapshot(String baseCurrency, BigDecimal exchangeRate, LocalDate rateDate, String source) {
        requireModifiable();
        this.baseCurrency = baseCurrency;
        this.exchangeRate = exchangeRate;
        this.exchangeRateDate = rateDate;
        this.exchangeRateSource = source;
        recalculateBaseAmounts();
    }
    private void recalculateBaseAmounts() {
        // Convert the precise line sums before rounding, as the fiscal breakdown does.
        baseNetAmount = MonetaryRounding.round(lines.stream().map(DocumentLine::getNetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).multiply(exchangeRate));
        baseTaxAmount = MonetaryRounding.round(lines.stream().map(DocumentLine::getTaxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).multiply(exchangeRate));
        baseTotalAmount = baseNetAmount.add(baseTaxAmount);
    }

    /**
     * Congela la identificación fiscal del destinatario tal y como está en maestros al emitir.
     *
     * <p>Es lo que alimenta el bloque {@code IDDestinatario} del registro de facturación. Si el
     * cliente cambia de NIF mañana, el registro ya remitido sigue siendo reproducible.</p>
     */
    public void applyCustomerTaxSnapshot(String taxId, TaxIdentificationType identificationType, String countryCode) {
        requireModifiable();
        this.customerTaxIdSnapshot = taxId;
        this.customerTaxIdentificationTypeSnapshot = identificationType;
        this.customerTaxCountrySnapshot = countryCode;
    }

    /**
     * Fija la clasificación fiscal de la factura: tipo (F1..R5) y, en las rectificativas, criterio
     * de rectificación y factura rectificada.
     *
     * <p>Los datos de la factura rectificada se congelan aquí como <em>snapshot</em>. El registro
     * que se remita a la AEAT debe reproducirse años después sin depender de que la factura
     * original siga existiendo o conserve el mismo número.</p>
     */
    public void classify(InvoiceKind invoiceKind, RectificationType rectificationType,
                         UUID rectifiedDocumentId, String rectifiedNumber, LocalDate rectifiedIssueDate) {
        requireModifiable();
        if (!type.isInvoice()) {
            throw new com.peraerp.platform.domain.BusinessRuleException(
                    "Solo las facturas admiten clasificación fiscal.");
        }
        this.invoiceKind = invoiceKind;
        this.rectificationType = rectificationType;
        this.rectifiedDocumentId = rectifiedDocumentId;
        this.rectifiedNumberSnapshot = rectifiedNumber;
        this.rectifiedIssueDateSnapshot = rectifiedIssueDate;
    }

    public void confirm() {
        if (status != DocumentStatus.DRAFT) {
            throw new com.peraerp.platform.domain.BusinessRuleException("Solo se pueden confirmar documentos en borrador.");
        }
        if (type.isInvoice()) {
            validateFiscalClassification();
        }
        status = DocumentStatus.CONFIRMED;
        if (type == DocumentType.QUOTE) quoteStatus = QuoteStatus.SENT;
    }

    /**
     * Una factura confirmada está expedida: a partir de ese momento es inmutable y solo se puede
     * corregir emitiendo una rectificativa.
     */
    public boolean isIssued() {
        return type.isInvoice() && status != DocumentStatus.DRAFT;
    }

    private void requireModifiable() {
        if (isIssued()) {
            throw new com.peraerp.platform.domain.BusinessRuleException(
                    "La factura " + documentNumber + " ya está expedida y no se puede modificar. "
                            + "Emite una factura rectificativa.");
        }
    }

    private void validateFiscalClassification() {
        if (invoiceKind == InvoiceKind.F2 && (!"EUR".equals(baseCurrency) || baseTotalAmount.abs().compareTo(BigDecimal.valueOf(400))>0))
            throw new com.peraerp.platform.domain.BusinessRuleException("La F2 de PERA admite el supuesto general hasta 400 € con IVA. Usa F1 para otros importes.");
        if (invoiceKind == null) {
            throw new com.peraerp.platform.domain.BusinessRuleException(
                    "Una factura debe indicar su tipo fiscal (F1, F2, F3 o R1 a R5) antes de expedirse.");
        }
        if (type == DocumentType.RECTIFYING_INVOICE) {
            if (!invoiceKind.isRectifying()) {
                throw new com.peraerp.platform.domain.BusinessRuleException(
                        "Una factura rectificativa debe usar un tipo R1 a R5; se indicó " + invoiceKind.code() + ".");
            }
            if (rectificationType == null) {
                throw new com.peraerp.platform.domain.BusinessRuleException(
                        "Una factura rectificativa debe indicar si rectifica por sustitución o por diferencias.");
            }
            if (rectifiedDocumentId == null || rectifiedNumberSnapshot == null || rectifiedIssueDateSnapshot == null) {
                throw new com.peraerp.platform.domain.BusinessRuleException(
                        "Una factura rectificativa debe referenciar la factura que rectifica.");
            }
        } else {
            if (invoiceKind.isRectifying()) {
                throw new com.peraerp.platform.domain.BusinessRuleException(
                        "Una factura ordinaria no puede usar el tipo rectificativo " + invoiceKind.code() + ".");
            }
            if (rectificationType != null || rectifiedDocumentId != null) {
                throw new com.peraerp.platform.domain.BusinessRuleException(
                        "Solo una factura rectificativa puede referenciar una factura rectificada.");
            }
        }
    }

    public void configureQuoteValidity(LocalDate validUntil) {
        requireQuote();
        if (validUntil == null || validUntil.isBefore(issueDate)) {
            throw new com.peraerp.platform.domain.BusinessRuleException("La validez del presupuesto no puede ser anterior a su fecha de emisión.");
        }
        if (quoteStatus != QuoteStatus.DRAFT) {
            throw new com.peraerp.platform.domain.BusinessRuleException("La validez solo se puede modificar en un presupuesto borrador.");
        }
        quoteValidUntil = validUntil;
    }
    public void acceptQuote(Instant decidedAt, LocalDate today) {
        requireQuote();
        expireQuoteIfDue(today);
        if (quoteStatus != QuoteStatus.SENT) {
            throw new com.peraerp.platform.domain.BusinessRuleException("Solo se pueden aceptar presupuestos enviados y vigentes.");
        }
        quoteStatus = QuoteStatus.ACCEPTED;
        quoteDecidedAt = decidedAt;
        quoteRejectionReason = null;
    }
    public void rejectQuote(String reason, Instant decidedAt, LocalDate today) {
        requireQuote();
        expireQuoteIfDue(today);
        if (quoteStatus != QuoteStatus.SENT) {
            throw new com.peraerp.platform.domain.BusinessRuleException("Solo se pueden rechazar presupuestos enviados y vigentes.");
        }
        quoteStatus = QuoteStatus.REJECTED;
        quoteDecidedAt = decidedAt;
        quoteRejectionReason = reason;
        status = DocumentStatus.CANCELLED;
    }
    public boolean expireQuoteIfDue(LocalDate today) {
        if (type == DocumentType.QUOTE && quoteStatus == QuoteStatus.SENT && quoteValidUntil.isBefore(today)) {
            quoteStatus = QuoteStatus.EXPIRED;
            status = DocumentStatus.CANCELLED;
            quoteDecidedAt = Instant.now();
            return true;
        }
        return false;
    }
    public void markConvertedTo(UUID targetId) {
        markConverted();
        convertedToId = targetId;
    }
    public void markConverted() {
        status = DocumentStatus.CONVERTED;
        if (type == DocumentType.QUOTE) quoteStatus = QuoteStatus.CONVERTED;
    }
    public void updatePaymentStatus(PaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }

    private void requireQuote() {
        if (type != DocumentType.QUOTE) {
            throw new com.peraerp.platform.domain.BusinessRuleException("La operación solo está disponible para presupuestos.");
        }
    }

    public String getDocumentNumber() { return documentNumber; }
    public DocumentType getType() { return type; }
    public DocumentStatus getStatus() { return status; }
    public InvoiceKind getInvoiceKind() { return invoiceKind; }
    public RectificationType getRectificationType() { return rectificationType; }
    /** Rectificativa anterior a la clasificación fiscal: guardaba el abono en positivo y había que restarlo. */
    public boolean isLegacyCreditNote() { return type == DocumentType.RECTIFYING_INVOICE && rectificationType == null; }
    public UUID getRectifiedDocumentId() { return rectifiedDocumentId; }
    public String getRectifiedNumberSnapshot() { return rectifiedNumberSnapshot; }
    public LocalDate getRectifiedIssueDateSnapshot() { return rectifiedIssueDateSnapshot; }
    public String getCustomerTaxIdSnapshot() { return customerTaxIdSnapshot; }
    public TaxIdentificationType getCustomerTaxIdentificationTypeSnapshot() { return customerTaxIdentificationTypeSnapshot; }
    public String getCustomerTaxCountrySnapshot() { return customerTaxCountrySnapshot; }
    public UUID getCustomerId() { return customerId; }
    public String getCustomerCodeSnapshot() { return customerCodeSnapshot; }
    public String getCustomerNameSnapshot() { return customerNameSnapshot; }
    public UUID getSalespersonId() { return salespersonId; }
    public UUID getNumberingSchemeId() { return numberingSchemeId; }

    /** La serie se fija al crear el documento, antes de expedirlo. */
    public void assignSeries(UUID numberingSchemeId) {
        requireModifiable();
        this.numberingSchemeId = numberingSchemeId;
    }

    /** Reposición: el documento lleva el material pero todos los importes a cero. */
    public void zeroAmounts(DocumentAmountsCalculator calculator) {
        requireModifiable();
        lines.forEach(DocumentLine::zeroPrice);
        recalculate(calculator);
    }
    public String getSalespersonName() { return salespersonName; }

    /** Asigna o quita el comercial. No pasa por {@code requireModifiable}: no forma parte de la factura fiscal. */
    public void assignSalesperson(UUID salespersonId, String salespersonName) {
        this.salespersonId = salespersonId;
        this.salespersonName = salespersonId == null ? null : salespersonName;
    }
    public LocalDate getIssueDate() { return issueDate; }
    public LocalDate getDueDate() { return dueDate; }
    public String getCurrency() { return currency; }
    public String getBaseCurrency() { return baseCurrency; }
    public BigDecimal getExchangeRate() { return exchangeRate; }
    public LocalDate getExchangeRateDate() { return exchangeRateDate; }
    public String getExchangeRateSource() { return exchangeRateSource; }
    public UUID getSourceDocumentId() { return sourceDocumentId; }
    public UUID getPaymentMethodId() { return paymentMethodId; }
    public QuoteStatus getQuoteStatus() { return quoteStatus; }
    public LocalDate getQuoteValidUntil() { return quoteValidUntil; }
    public Instant getQuoteDecidedAt() { return quoteDecidedAt; }
    public String getQuoteRejectionReason() { return quoteRejectionReason; }
    public PaymentStatus getPaymentStatus() { return paymentStatus; }
    public BigDecimal getNetAmount() { return netAmount; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public BigDecimal getBaseNetAmount() { return baseNetAmount; }
    public BigDecimal getBaseTaxAmount() { return baseTaxAmount; }
    public BigDecimal getBaseTotalAmount() { return baseTotalAmount; }
    public String getNotes() { return notes; }
    public List<DocumentLine> getLines() { return List.copyOf(lines); }
}
