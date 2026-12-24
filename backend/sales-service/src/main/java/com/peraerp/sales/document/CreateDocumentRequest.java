package com.peraerp.sales.document;

import com.peraerp.sales.verifactu.domain.InvoiceKind;
import com.peraerp.sales.verifactu.domain.RectificationType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateDocumentRequest(
        @NotNull DocumentType type,
        @NotNull UUID customerId,
        @NotBlank @Size(max = 60) String customerCode,
        @NotBlank @Size(max = 180) String customerName,
        @NotNull LocalDate issueDate,
        LocalDate dueDate,
        @Size(min = 3, max = 3) String currency,
        UUID paymentMethodId,
        String notes,
        boolean confirm,
        @NotEmpty List<@Valid DocumentLineRequest> lines,
        UUID numberingSchemeId,
        InvoiceKind invoiceKind,
        RectificationType rectificationType,
        UUID rectifiedDocumentId,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Comercial del documento. Si se omite, el de la ficha del cliente.")
        UUID salespersonId,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Número a mano, solo en series que lo piden. No cambia el contador.")
        @Size(max = 60) String documentNumber,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Referencia para facturar por separado: obra, proyecto, tienda...")
        @Size(max = 120) String billingReference
) {
    public CreateDocumentRequest(DocumentType type, UUID customerId, String customerCode, String customerName,
                                 LocalDate issueDate, LocalDate dueDate, String currency, UUID paymentMethodId,
                                 String notes, boolean confirm, List<DocumentLineRequest> lines,
                                 UUID numberingSchemeId, InvoiceKind invoiceKind, RectificationType rectificationType,
                                 UUID rectifiedDocumentId, UUID salespersonId, String documentNumber) {
        this(type, customerId, customerCode, customerName, issueDate, dueDate, currency, paymentMethodId,
                notes, confirm, lines, numberingSchemeId, invoiceKind, rectificationType, rectifiedDocumentId,
                salespersonId, documentNumber, null);
    }
    public CreateDocumentRequest(DocumentType type, UUID customerId, String customerCode, String customerName,
                                 LocalDate issueDate, LocalDate dueDate, String currency, UUID paymentMethodId,
                                 String notes, boolean confirm, List<DocumentLineRequest> lines,
                                 UUID numberingSchemeId, InvoiceKind invoiceKind, RectificationType rectificationType,
                                 UUID rectifiedDocumentId, UUID salespersonId) {
        this(type, customerId, customerCode, customerName, issueDate, dueDate, currency, paymentMethodId,
                notes, confirm, lines, numberingSchemeId, invoiceKind, rectificationType, rectifiedDocumentId,
                salespersonId, null);
    }
    public CreateDocumentRequest(DocumentType type, UUID customerId, String customerCode, String customerName,
                                 LocalDate issueDate, LocalDate dueDate, String currency, UUID paymentMethodId,
                                 String notes, boolean confirm, List<DocumentLineRequest> lines,
                                 UUID numberingSchemeId, InvoiceKind invoiceKind, RectificationType rectificationType,
                                 UUID rectifiedDocumentId) {
        this(type, customerId, customerCode, customerName, issueDate, dueDate, currency, paymentMethodId,
                notes, confirm, lines, numberingSchemeId, invoiceKind, rectificationType, rectifiedDocumentId,
                null, null);
    }
    public CreateDocumentRequest(DocumentType type, UUID customerId, String customerCode, String customerName,
                                 LocalDate issueDate, LocalDate dueDate, String currency, UUID paymentMethodId,
                                 String notes, boolean confirm, List<DocumentLineRequest> lines) {
        this(type, customerId, customerCode, customerName, issueDate, dueDate, currency, paymentMethodId,
                notes, confirm, lines, null);
    }

    public CreateDocumentRequest(DocumentType type, UUID customerId, String customerCode, String customerName,
                                 LocalDate issueDate, LocalDate dueDate, String currency, UUID paymentMethodId,
                                 String notes, boolean confirm, List<DocumentLineRequest> lines,
                                 UUID numberingSchemeId) {
        this(type, customerId, customerCode, customerName, issueDate, dueDate, currency, paymentMethodId,
                notes, confirm, lines, numberingSchemeId, null, null, null);
    }
}
