package com.peraerp.sales.billing;

import com.peraerp.sales.document.CommercialDocument;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class BillingDtos {
    private BillingDtos() {}

    public record CalendarRequest(@NotBlank @Size(max = 80) String name,
                                  Set<@NotNull @Min(1) @Max(7) Integer> weekDays,
                                  Set<@NotNull @Min(1) @Max(31) Integer> monthDays, boolean active) {}

    public record CalendarResponse(UUID id, String name, List<Integer> weekDays, List<Integer> monthDays, boolean active) {
        static CalendarResponse from(BillingCalendar calendar) {
            return new CalendarResponse(calendar.getId(), calendar.getName(), calendar.getWeekDays(),
                    calendar.getMonthDays(), calendar.isActive());
        }
    }

    public record RuleRequest(UUID calendarId, @NotNull BillingGrouping grouping) {}

    public record RuleResponse(UUID customerId, UUID calendarId, BillingGrouping grouping) {
        static RuleResponse from(CustomerBillingRule rule) {
            return new RuleResponse(rule.getCustomerId(), rule.getCalendarId(), rule.getGrouping());
        }
    }

    /** Albaranes sin facturar de un calendario; {@code calendarId} nulo son los clientes sin calendario. */
    public record Pending(UUID calendarId, String name, LocalDate through, long dueNotes, long pendingNotes) {}

    /**
     * @param through  hasta qué fecha de albarán; nulo, hasta el último día de facturación de cada calendario
     * @param grouping nulo, la de cada cliente
     */
    public record PreviewRequest(@NotNull Set<@NotNull UUID> calendarIds, boolean withoutCalendar, LocalDate through,
                                 BillingGrouping grouping, @NotNull LocalDate invoiceDate) {}

    public record Note(UUID id, String number, LocalDate issueDate, String reference, BigDecimal total) {
        static Note from(CommercialDocument document) {
            return new Note(document.getId(), document.getDocumentNumber(), document.getIssueDate(),
                    document.getBillingReference(), document.getTotalAmount());
        }
    }

    public enum Warning { ZERO_TOTAL, MISSING_TAX_ID, SIMPLIFIED_SERIES, LATE }

    /** Una factura propuesta. */
    public record Group(UUID customerId, String customerCode, String customerName, String currency,
                        LocalDate invoiceDate, String series, BigDecimal netAmount, BigDecimal taxAmount,
                        BigDecimal totalAmount, List<Note> notes, List<Warning> warnings) {}

    public record IssueRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> documentIds,
                               @NotNull LocalDate invoiceDate, UUID bankId) {}
}
