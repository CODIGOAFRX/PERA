package com.peraerp.finance.receivable;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Mantiene coherentes el vencimiento y la factura con lo que le ocurre a sus recibos. Lo usan el
 * cobro directo y la liquidación de remesas, para que ambos caminos hagan exactamente lo mismo.
 */
@Component
public class InvoiceCollectionTracker {

    private final DocumentDueDateRepository dueDates;
    private final ReceiptRepository receipts;
    private final InvoicePaymentNotifier notifier;

    public InvoiceCollectionTracker(DocumentDueDateRepository dueDates, ReceiptRepository receipts,
                                    InvoicePaymentNotifier notifier) {
        this.dueDates = dueDates;
        this.receipts = receipts;
        this.notifier = notifier;
    }

    /** Actualiza lo cobrado del vencimiento sumando sus recibos cobrados, que pueden ser varias partes. */
    public void refreshDueDate(Receipt receipt) {
        if (receipt.getDueDateId() == null) {
            return;
        }
        dueDates.findByIdAndCompanyId(receipt.getDueDateId(), receipt.getCompanyId()).ifPresent(dueDate ->
                dueDate.applyPaid(receipts.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(
                                receipt.getCompanyId(), receipt.getDocumentId()).stream()
                        .filter(item -> receipt.getDueDateId().equals(item.getDueDateId()) && item.getStatus() == ReceiptStatus.COLLECTED)
                        .map(Receipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    /**
     * Recalcula el estado de cobro de las facturas afectadas y lo traslada a Ventas.
     *
     * @return falso si alguna factura no se pudo actualizar en Ventas.
     */
    public boolean refreshInvoices(UUID companyId, Collection<Receipt> changed) {
        Set<UUID> documentIds = new LinkedHashSet<>();
        changed.forEach(receipt -> documentIds.add(receipt.getDocumentId()));
        boolean allUpdated = true;
        for (UUID documentId : documentIds) {
            allUpdated &= refreshDocument(companyId, documentId);
        }
        return allUpdated;
    }

    public boolean refreshDocument(UUID companyId, UUID documentId) {
        return notifier.notify(documentId, InvoicePaymentStatus.of(
                receipts.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(companyId, documentId)));
    }
}
