package com.peraerp.finance.receivable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Datos del documento según Ventas, para no fiarse del importe que mande la pantalla. */
public interface SalesDocumentClient {
    SalesDocument find(UUID documentId);

    /** Documentos de los que viene este: los albaranes de una factura, su presupuesto... */
    List<UUID> origins(UUID documentId);

    record SalesDocument(UUID id, String number, String type, String status, UUID customerId, String customerCode,
                         String customerName, LocalDate issueDate, LocalDate dueDate, String currency,
                         UUID paymentMethodId, String paymentStatus, BigDecimal totalAmount) {}
}
