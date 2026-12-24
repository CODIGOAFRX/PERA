package com.peraerp.finance.receivable;

import com.peraerp.finance.cash.CashService;
import com.peraerp.finance.config.CurrentCompanyProvider;
import com.peraerp.finance.payment.PaymentMethodRepository;
import com.peraerp.finance.receivable.CollectionDtos.*;
import com.peraerp.finance.receivable.ReceiptDtos.IssueReceiptsRequest;
import com.peraerp.finance.receivable.ReceiptDtos.ReceiptResponse;
import com.peraerp.finance.receivable.SalesDocumentClient.SalesDocument;
import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cobros de un documento. En una factura, cada pago salda sus recibos por orden de vencimiento y, si no llega, cobra
 * una parte. Antes de facturar, el pago es una entrega a cuenta que se descuenta de los vencimientos de la factura.
 */
@Service
public class DocumentCollectionService {
    private static final Set<String> ADVANCE_TYPES = Set.of("QUOTE", "SALES_ORDER", "DELIVERY_NOTE");

    private final SalesDocumentClient sales;
    private final DocumentDueDateRepository dueDates;
    private final ReceiptRepository receipts;
    private final CustomerAdvanceRepository advances;
    private final PaymentMethodRepository paymentMethods;
    private final PaymentScheduleCalculator calculator;
    private final CollectionNumbering numbering;
    private final InvoiceCollectionTracker tracker;
    private final ReceiptService receiptService;
    private final CashService cash;
    private final CurrentCompanyProvider company;

    public DocumentCollectionService(SalesDocumentClient sales, DocumentDueDateRepository dueDates, ReceiptRepository receipts,
                                     CustomerAdvanceRepository advances, PaymentMethodRepository paymentMethods,
                                     PaymentScheduleCalculator calculator, CollectionNumbering numbering,
                                     InvoiceCollectionTracker tracker, ReceiptService receiptService, CashService cash,
                                     CurrentCompanyProvider company) {
        this.sales = sales; this.dueDates = dueDates; this.receipts = receipts; this.advances = advances;
        this.paymentMethods = paymentMethods; this.calculator = calculator; this.numbering = numbering;
        this.tracker = tracker; this.receiptService = receiptService; this.cash = cash; this.company = company;
    }

    @Transactional(readOnly = true)
    public CollectionResponse find(UUID documentId) {
        return response(sales.find(documentId), true);
    }

    /** Genera los vencimientos y recibos de la factura, descontando antes lo entregado a cuenta. */
    @Transactional
    public CollectionResponse prepare(UUID documentId) {
        SalesDocument invoice = requireInvoice(documentId);
        boolean discounted = ensureSchedule(invoice);
        return response(invoice, !discounted || notifySales(invoice));
    }

    @Transactional
    public CollectionResponse pay(UUID documentId, PaymentRequest payment) {
        SalesDocument document = sales.find(documentId);
        if (ADVANCE_TYPES.contains(document.type())) {
            advance(document, payment);
            return response(document, true);
        }
        requireInvoice(document);
        ensureSchedule(document);
        List<Receipt> open = live(documentId).stream()
                .filter(receipt -> receipt.getStatus() == ReceiptStatus.PENDING && receipt.getRemittanceId() == null).toList();
        if (open.isEmpty()) throw new BusinessRuleException("Esta factura no tiene recibos pendientes de cobro.");
        receiptService.distribute(open, payment);
        return response(document, notifySales(document));
    }

    /** Cambia fechas e importes de lo que falta por cobrar. Lo ya cobrado no se toca. */
    @Transactional
    public CollectionResponse reschedule(UUID documentId, ScheduleRequest request) {
        SalesDocument invoice = requireInvoice(documentId);
        ensureSchedule(invoice);
        List<Receipt> unpaid = live(documentId).stream().filter(receipt -> receipt.getStatus() != ReceiptStatus.COLLECTED).toList();
        if (unpaid.stream().anyMatch(receipt -> receipt.getStatus() == ReceiptStatus.REMITTED
                || receipt.getStatus() == ReceiptStatus.PENDING && receipt.getRemittanceId() != null)) {
            throw new BusinessRuleException("Hay recibos de esta factura en una remesa. Sácalos antes de cambiar los vencimientos.");
        }
        List<DocumentDueDate> schedule = dueDates.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumber(company.requireCompanyId(), documentId);
        BigDecimal pending = schedule.stream().filter(due -> due.getStatus() != DueDateStatus.CANCELLED)
                .map(due -> due.getAmount().subtract(due.getPaidAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pending.signum() <= 0) throw new BusinessRuleException("Esta factura ya está cobrada.");
        BigDecimal planned = request.installments().stream().map(Installment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (planned.subtract(pending).abs().compareTo(ReceiptService.CENT_TOLERANCE) > 0) {
            throw new BusinessRuleException("Los vencimientos deben sumar lo pendiente: " + money(pending) + " " + invoice.currency() + ".");
        }
        if (request.installments().stream().anyMatch(item -> item.dueDate().isBefore(invoice.issueDate()))) {
            throw new BusinessRuleException("Un vencimiento no puede ser anterior a la factura.");
        }
        unpaid.forEach(Receipt::cancel);
        schedule.stream().filter(due -> due.getStatus() != DueDateStatus.CANCELLED).forEach(DocumentDueDate::closeUnpaid);
        int number = schedule.stream().mapToInt(DocumentDueDate::getInstallmentNumber).max().orElse(0);
        BigDecimal rounding = pending.subtract(planned); // Restos de menos de un céntimo de vencimientos antiguos.
        for (Installment item : request.installments().stream().sorted(Comparator.comparing(Installment::dueDate)).toList()) {
            dueDates.save(new DocumentDueDate(company.requireCompanyId(), documentId, ++number, item.dueDate(), item.amount().add(rounding)));
            rounding = BigDecimal.ZERO;
        }
        receiptService.issue(issueRequest(invoice));
        return response(invoice, notifySales(invoice));
    }

    @Transactional
    public AdvanceResponse refund(UUID advanceId, RefundRequest request) {
        CustomerAdvance advance = advances.findByIdAndCompanyId(advanceId, company.requireCompanyId())
                .orElseThrow(() -> new ResourceNotFoundException("Entrega a cuenta", advanceId));
        if (request.refundDate().isAfter(LocalDate.now())) throw new BusinessRuleException("La fecha de devolución no puede ser futura.");
        try {
            advance.refund(request.refundDate(), request.reason().trim());
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        return AdvanceResponse.from(advance);
    }

    private void advance(SalesDocument document, PaymentRequest payment) {
        if (!"CONFIRMED".equals(document.status())) {
            throw new BusinessRuleException("Solo se puede entregar a cuenta en un documento confirmado y sin convertir.");
        }
        ReceiptService.validate(payment);
        // Pedir antes el número pone en fila los pagos simultáneos: el segundo ya ve lo que entregó el primero.
        String number = numbering.nextReceiptNumber(company.requireCompanyId(), LocalDate.now().getYear());
        BigDecimal delivered = related(document.id()).stream().map(CustomerAdvance::available).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (delivered.add(payment.amount()).subtract(document.totalAmount()).compareTo(ReceiptService.CENT_TOLERANCE) > 0) {
            throw new BusinessRuleException("La entrega supera lo pendiente del documento: "
                    + money(document.totalAmount().subtract(delivered)) + " " + document.currency() + ".");
        }
        CustomerAdvance advance = advances.save(new CustomerAdvance(company.requireCompanyId(), number, document, payment.amount(),
                payment.collectionDate(), payment.method(), blankToNull(payment.notes())));
        if (payment.cashSessionId() != null) cash.recordAdvance(advance.getCompanyId(), payment.cashSessionId(), advance);
    }

    /** @return si se ha descontado alguna entrega a cuenta. */
    private boolean ensureSchedule(SalesDocument invoice) {
        UUID companyId = company.requireCompanyId();
        List<DocumentDueDate> existing = dueDates.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumber(companyId, invoice.id());
        if (!existing.isEmpty()) {
            if (existing.stream().anyMatch(due -> due.getStatus() != DueDateStatus.PAID && due.getStatus() != DueDateStatus.CANCELLED)) {
                receiptService.issueMissing(issueRequest(invoice));
            }
            return false;
        }
        if ("PAID".equals(invoice.paymentStatus())) throw new BusinessRuleException("Esta factura ya consta como cobrada.");
        if (invoice.totalAmount().signum() <= 0) throw new BusinessRuleException("Esta factura no tiene importe que cobrar.");
        BigDecimal pending = invoice.totalAmount();
        int number = 0;
        for (CustomerAdvance advance : related(invoice.id())) {
            BigDecimal applied = advance.available().min(pending);
            if (applied.signum() <= 0 || !advance.getCurrencyCode().equals(invoice.currency())) continue;
            advance.apply(applied);
            pending = pending.subtract(applied);
            DocumentDueDate due = dueDates.save(new DocumentDueDate(companyId, invoice.id(), ++number, advance.getCollectionDate(), applied));
            due.applyPaid(applied);
            Receipt receipt = new Receipt(companyId, numbering.nextReceiptNumber(companyId, LocalDate.now().getYear()), due,
                    invoice.customerId(), invoice.customerCode(), invoice.customerName(), invoice.number(), invoice.currency());
            receipt.collect(advance.getCollectionDate(), advance.getCollectionMethod(),
                    "Entrega a cuenta " + advance.getReceiptNumber() + " en " + advance.getDocumentNumber());
            receipts.save(receipt);
        }
        boolean discounted = number > 0;
        if (pending.signum() > 0) {
            List<ScheduleItem> plan = invoice.paymentMethodId() == null
                    ? List.of(new ScheduleItem(1, invoice.dueDate() == null ? invoice.issueDate() : invoice.dueDate(), pending))
                    : calculator.calculate(pending, invoice.issueDate(), paymentMethods.findByIdAndCompanyId(invoice.paymentMethodId(), companyId)
                            .orElseThrow(() -> new ResourceNotFoundException("Forma de pago", invoice.paymentMethodId())).getRules());
            for (ScheduleItem item : plan) {
                dueDates.save(new DocumentDueDate(companyId, invoice.id(), ++number, item.dueDate(), item.amount()));
            }
            receiptService.issue(issueRequest(invoice));
        }
        return discounted;
    }

    private CollectionResponse response(SalesDocument document, boolean updated) {
        List<Receipt> live = live(document.id());
        List<CustomerAdvance> delivered = related(document.id());
        boolean invoice = "INVOICE".equals(document.type());
        boolean prepared = !dueDates.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumber(company.requireCompanyId(), document.id()).isEmpty();
        BigDecimal collected = live.stream().filter(receipt -> receipt.getStatus() == ReceiptStatus.COLLECTED)
                .map(Receipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Sin vencimientos todavía: lo entregado a cuenta es lo que lleva cobrado.
        if (!prepared) collected = invoice && "PAID".equals(document.paymentStatus()) ? document.totalAmount()
                : delivered.stream().map(CustomerAdvance::available).reduce(BigDecimal.ZERO, BigDecimal::add).min(document.totalAmount().max(BigDecimal.ZERO));
        return new CollectionResponse(document.id(), document.currency(), document.totalAmount(), collected,
                document.totalAmount().subtract(collected), prepared, live.stream().map(ReceiptResponse::from).toList(),
                delivered.stream().map(AdvanceResponse::from).toList(), updated);
    }

    private List<Receipt> live(UUID documentId) {
        return receipts.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(company.requireCompanyId(), documentId).stream()
                .filter(receipt -> receipt.getStatus() != ReceiptStatus.CANCELLED)
                .sorted(Comparator.comparing(Receipt::getDueDate).thenComparing(Receipt::getInstallmentNumber).thenComparing(Receipt::getReceiptNumber))
                .toList();
    }

    private List<CustomerAdvance> related(UUID documentId) {
        List<UUID> ids = new ArrayList<>(sales.origins(documentId));
        ids.add(documentId);
        return advances.findAllByCompanyIdAndDocumentIdInOrderByCollectionDateAscReceiptNumberAsc(company.requireCompanyId(), ids);
    }

    private SalesDocument requireInvoice(UUID documentId) { return requireInvoice(sales.find(documentId)); }

    private static SalesDocument requireInvoice(SalesDocument document) {
        if (!"INVOICE".equals(document.type())) throw new BusinessRuleException("Los vencimientos son solo de las facturas.");
        if (!"CONFIRMED".equals(document.status())) throw new BusinessRuleException("La factura tiene que estar expedida para cobrarla.");
        return document;
    }

    private boolean notifySales(SalesDocument invoice) {
        return tracker.refreshDocument(company.requireCompanyId(), invoice.id());
    }

    private static IssueReceiptsRequest issueRequest(SalesDocument invoice) {
        return new IssueReceiptsRequest(invoice.id(), invoice.number(), invoice.customerId(), invoice.customerCode(), invoice.customerName(), invoice.currency());
    }

    static String money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
