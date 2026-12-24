package com.peraerp.finance.receivable;

import com.peraerp.finance.cash.CashService;
import com.peraerp.finance.config.CurrentCompanyProvider;
import com.peraerp.finance.payment.PaymentMethod;
import com.peraerp.finance.payment.PaymentMethodRepository;
import com.peraerp.finance.receivable.CollectionDtos.*;
import com.peraerp.finance.receivable.SalesDocumentClient.SalesDocument;
import com.peraerp.finance.remittance.RemittanceAuditRecorder;
import com.peraerp.finance.remittance.RemittanceRepository;
import com.peraerp.platform.domain.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DocumentCollectionServiceTest {
    private static final LocalDate TODAY = LocalDate.now();

    @Mock SalesDocumentClient sales;
    @Mock DocumentDueDateRepository dueDates;
    @Mock ReceiptRepository receipts;
    @Mock CustomerAdvanceRepository advances;
    @Mock PaymentMethodRepository paymentMethods;
    @Mock CollectionSequenceRepository sequences;
    @Mock InvoicePaymentNotifier notifier;
    @Mock CashService cash;
    @Mock CurrentCompanyProvider company;
    @Mock RemittanceRepository remittances;
    @Mock RemittanceAuditRecorder audit;

    private final UUID companyId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID methodId = UUID.randomUUID();
    private final UUID invoiceId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final List<DocumentDueDate> schedule = new ArrayList<>();
    private final List<Receipt> stored = new ArrayList<>();
    private final List<CustomerAdvance> delivered = new ArrayList<>();
    private DocumentCollectionService service;

    @BeforeEach
    void setUp() {
        when(company.requireCompanyId()).thenReturn(companyId);
        when(notifier.notify(any(), any())).thenReturn(true);
        when(sequences.findForUpdate(eq(companyId), any(), anyInt()))
                .thenReturn(Optional.of(new CollectionSequence(companyId, CollectionSequence.RECEIPT, TODAY.getYear())));
        when(dueDates.save(any())).thenAnswer(call -> keep(call.getArgument(0), schedule));
        when(receipts.save(any())).thenAnswer(call -> keep(call.getArgument(0), stored));
        when(advances.save(any())).thenAnswer(call -> keep(call.getArgument(0), delivered));
        when(dueDates.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumber(companyId, invoiceId)).thenAnswer(call ->
                schedule.stream().sorted(Comparator.comparing(DocumentDueDate::getInstallmentNumber)).toList());
        when(dueDates.findByIdAndCompanyId(any(), eq(companyId))).thenAnswer(call ->
                schedule.stream().filter(due -> due.getId().equals(call.getArgument(0))).findFirst());
        when(receipts.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(companyId, invoiceId)).thenAnswer(call -> List.copyOf(stored));
        when(advances.findAllByCompanyIdAndDocumentIdInOrderByCollectionDateAscReceiptNumberAsc(eq(companyId), any())).thenAnswer(call ->
                delivered.stream().filter(item -> call.<Collection<UUID>>getArgument(1).contains(item.getDocumentId())).toList());
        when(advances.findByIdAndCompanyId(any(), eq(companyId))).thenAnswer(call ->
                delivered.stream().filter(item -> item.getId().equals(call.getArgument(0))).findFirst());
        PaymentMethod method = new PaymentMethod(companyId, "30-60", "Dos plazos");
        method.addRule(1, 30, new BigDecimal("50"));
        method.addRule(2, 60, new BigDecimal("50"));
        when(paymentMethods.findByIdAndCompanyId(methodId, companyId)).thenReturn(Optional.of(method));
        when(sales.find(invoiceId)).thenReturn(document(invoiceId, "INVOICE", "CONFIRMED"));
        when(sales.find(orderId)).thenReturn(document(orderId, "SALES_ORDER", "CONFIRMED"));
        when(sales.origins(orderId)).thenReturn(List.of());
        when(sales.origins(invoiceId)).thenReturn(List.of(orderId));

        CollectionNumbering numbering = new CollectionNumbering(sequences);
        InvoiceCollectionTracker tracker = new InvoiceCollectionTracker(dueDates, receipts, notifier);
        ReceiptService receiptService = new ReceiptService(receipts, dueDates, remittances, numbering, tracker, cash, company, audit);
        service = new DocumentCollectionService(sales, dueDates, receipts, advances, paymentMethods,
                new PaymentScheduleCalculator(), numbering, tracker, receiptService, cash, company);
    }

    @Test
    void advancesOnTheOrderAreDiscountedFromTheInvoiceBeforeSplittingTheRest() {
        UUID session = UUID.randomUUID();
        service.pay(orderId, new PaymentRequest(new BigDecimal("20"), TODAY, CollectionMethod.CASH, session, null));
        CollectionResponse order = service.pay(orderId, payment("11", CollectionMethod.CARD));
        assertThat(order.collected()).isEqualByComparingTo("31");
        assertThat(order.pending()).isEqualByComparingTo("90");
        verify(cash).recordAdvance(eq(companyId), eq(session), any());

        CollectionResponse invoice = service.prepare(invoiceId);

        assertThat(invoice.collected()).isEqualByComparingTo("31");
        assertThat(invoice.pending()).isEqualByComparingTo("90");
        assertThat(schedule).extracting(due -> due.getAmount().intValue()).containsExactly(20, 11, 45, 45);
        assertThat(delivered).allSatisfy(item -> assertThat(item.available()).isZero());
        verify(notifier).notify(invoiceId, InvoicePaymentStatus.PARTIALLY_PAID);

        // Volver a prepararla no descuenta dos veces.
        service.prepare(invoiceId);
        assertThat(schedule).hasSize(4);
        assertThatThrownBy(() -> service.refund(delivered.getFirst().getId(), new RefundRequest(TODAY, "Cancela")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void anAdvanceCannotExceedTheDocumentAndARefundedOneIsNotDiscounted() {
        service.pay(orderId, payment("100", CollectionMethod.CARD));
        assertThatThrownBy(() -> service.pay(orderId, payment("21.01", CollectionMethod.CASH)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("21,00");

        service.refund(delivered.getFirst().getId(), new RefundRequest(TODAY, "El cliente cancela"));

        assertThat(service.prepare(invoiceId).collected()).isZero();
        when(sales.find(orderId)).thenReturn(document(orderId, "SALES_ORDER", "CONVERTED"));
        assertThatThrownBy(() -> service.pay(orderId, payment("1", CollectionMethod.CASH))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void anInvoiceIsPaidInTwoWaysAndNeverTwice() {
        service.pay(invoiceId, payment("70", CollectionMethod.CASH));
        assertThat(schedule).extracting(DocumentDueDate::getStatus).containsExactly(DueDateStatus.PAID, DueDateStatus.PARTIALLY_PAID);

        assertThat(service.pay(invoiceId, payment("51", CollectionMethod.CARD)).pending()).isZero();

        verify(notifier).notify(invoiceId, InvoicePaymentStatus.PAID);
        assertThatThrownBy(() -> service.pay(invoiceId, payment("1", CollectionMethod.CARD))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void theRemainingInstallmentsCanBeChangedKeepingWhatWasPaid() {
        service.pay(invoiceId, payment("21", CollectionMethod.CASH));

        assertThatThrownBy(() -> service.reschedule(invoiceId, plan("50", "40")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("100,00");
        CollectionResponse changed = service.reschedule(invoiceId, plan("30", "30", "40"));

        assertThat(changed.collected()).isEqualByComparingTo("21");
        assertThat(changed.pending()).isEqualByComparingTo("100");
        assertThat(changed.receipts()).filteredOn(item -> item.status() == ReceiptStatus.PENDING)
                .extracting(item -> item.amount().intValue()).containsExactly(30, 30, 40);
        assertThat(schedule.stream().filter(due -> due.getStatus() != DueDateStatus.CANCELLED)
                .map(DocumentDueDate::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("121");
    }

    @Test
    void receiptsInTheBankBlockTheChange() {
        service.prepare(invoiceId);
        stored.getFirst().assignTo(UUID.randomUUID());
        assertThatThrownBy(() -> service.reschedule(invoiceId, plan("121"))).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("remesa");
    }

    private static ScheduleRequest plan(String... amounts) {
        List<Installment> items = new ArrayList<>();
        for (String amount : amounts) items.add(new Installment(TODAY.plusDays(10L * (items.size() + 1)), new BigDecimal(amount)));
        return new ScheduleRequest(items);
    }

    private static PaymentRequest payment(String amount, CollectionMethod method) {
        return new PaymentRequest(new BigDecimal(amount), TODAY, method, null, null);
    }

    private SalesDocument document(UUID id, String type, String status) {
        return new SalesDocument(id, type + "-1", type, status, customerId, "C001", "Cliente Demo", TODAY, null, "EUR",
                methodId, "PENDING", new BigDecimal("121.00"));
    }

    private static <T> T keep(T item, List<T> list) {
        ReflectionTestUtils.setField(item, "id", UUID.randomUUID());
        list.add(item);
        return item;
    }
}
