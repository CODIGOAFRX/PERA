package com.peraerp.finance.receivable;

import com.peraerp.finance.receivable.ReceiptDtos.ReceiptResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class CollectionDtos {
    private CollectionDtos() {}

    /** Un pago del cliente. */
    public record PaymentRequest(@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal amount,
                                 @NotNull LocalDate collectionDate, @NotNull CollectionMethod method,
                                 UUID cashSessionId, @Size(max = 500) String notes) {}

    /** Un pago que se reparte entre varios recibos del mismo cliente, del más antiguo al más reciente. */
    public record ReceiptsPaymentRequest(@NotEmpty @Size(max = 200) List<@NotNull UUID> receiptIds, @NotNull @Valid PaymentRequest payment) {}

    public record ScheduleRequest(@NotEmpty @Size(max = 60) List<@NotNull @Valid Installment> installments) {}

    public record Installment(@NotNull LocalDate dueDate,
                              @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 2) BigDecimal amount) {}

    public record RefundRequest(@NotNull LocalDate refundDate, @NotBlank @Size(max = 300) String reason) {}

    public record AdvanceResponse(UUID id, String receiptNumber, UUID documentId, String documentNumber, BigDecimal amount,
                                  BigDecimal available, LocalDate collectionDate, CollectionMethod method,
                                  LocalDate refundDate, String notes) {
        static AdvanceResponse from(CustomerAdvance advance) {
            return new AdvanceResponse(advance.getId(), advance.getReceiptNumber(), advance.getDocumentId(), advance.getDocumentNumber(),
                    advance.getAmount(), advance.available(), advance.getCollectionDate(), advance.getCollectionMethod(),
                    advance.getRefundDate(), advance.getNotes());
        }
    }

    /** Cómo va el cobro de un documento. {@code invoiceUpdated} es falso si no se pudo avisar a Ventas. */
    public record CollectionResponse(UUID documentId, String currency, BigDecimal total, BigDecimal collected, BigDecimal pending,
                                     boolean prepared, List<ReceiptResponse> receipts, List<AdvanceResponse> advances,
                                     boolean invoiceUpdated) {}
}
