package com.peraerp.sales.accounting;

import com.peraerp.sales.document.CommercialDocument;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record AccountingInvoiceSnapshot(UUID id, String number, String type, String status, LocalDate issueDate,
                                        String customerCode, String customerName, String baseCurrency,
                                        BigDecimal baseNetAmount, BigDecimal baseTaxAmount, BigDecimal baseTotalAmount) {
    /**
     * {@code replaced} es la factura original de una rectificativa por sustitución, que ya se contabilizó entera:
     * a Contabilidad solo va la diferencia. Las demás rectificativas ya traen la variación con su signo.
     */
    static AccountingInvoiceSnapshot from(CommercialDocument document, CommercialDocument replaced) {
        return new AccountingInvoiceSnapshot(document.getId(), document.getDocumentNumber(), document.getType().name(),
                document.getStatus().name(), document.getIssueDate(), document.getCustomerCodeSnapshot(),
                document.getCustomerNameSnapshot(), document.getBaseCurrency(),
                amount(document, replaced, CommercialDocument::getBaseNetAmount),
                amount(document, replaced, CommercialDocument::getBaseTaxAmount),
                amount(document, replaced, CommercialDocument::getBaseTotalAmount));
    }

    private static BigDecimal amount(CommercialDocument document, CommercialDocument replaced,
                                     java.util.function.Function<CommercialDocument, BigDecimal> value) {
        BigDecimal amount = value.apply(document);
        if (document.isLegacyCreditNote()) return amount.negate();
        return replaced == null ? amount : amount.subtract(value.apply(replaced));
    }
}
