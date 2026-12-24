package com.peraerp.finance.receivable;

import com.peraerp.finance.cash.CashService;
import com.peraerp.finance.config.CurrentCompanyProvider;
import com.peraerp.finance.receivable.CollectionDtos.PaymentRequest;
import com.peraerp.finance.receivable.ReceiptDtos.CollectReceiptRequest;
import com.peraerp.finance.receivable.ReceiptDtos.IssueReceiptsRequest;
import com.peraerp.finance.receivable.ReceiptDtos.ReceiptOperationResponse;
import com.peraerp.finance.receivable.ReceiptDtos.ReceiptResponse;
import com.peraerp.finance.receivable.ReceiptDtos.ReopenReceiptRequest;
import com.peraerp.finance.receivable.ReceiptDtos.ReturnReceiptRequest;
import com.peraerp.finance.remittance.RemittanceRepository;
import com.peraerp.finance.remittance.RemittanceAuditRecorder;
import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

@Service
public class ReceiptService {
    /** Diferencias por debajo del céntimo: vencimientos antiguos guardados con cuatro decimales. */
    static final BigDecimal CENT_TOLERANCE = new BigDecimal("0.005");

    private final ReceiptRepository repository;
    private final DocumentDueDateRepository dueDates;
    private final RemittanceRepository remittances;
    private final CollectionNumbering numbering;
    private final InvoiceCollectionTracker tracker;
    private final CashService cashService;
    private final CurrentCompanyProvider companyProvider;
    private final RemittanceAuditRecorder audit;

    public ReceiptService(ReceiptRepository repository, DocumentDueDateRepository dueDates,
                          RemittanceRepository remittances, CollectionNumbering numbering,
                          InvoiceCollectionTracker tracker, CashService cashService,
                          CurrentCompanyProvider companyProvider, RemittanceAuditRecorder audit) {
        this.repository = repository;
        this.dueDates = dueDates;
        this.remittances = remittances;
        this.numbering = numbering;
        this.tracker = tracker;
        this.cashService = cashService;
        this.companyProvider = companyProvider;
        this.audit = audit;
    }

    /** Emite un recibo por cada vencimiento pendiente de la factura que todavía no lo tenga. */
    @Transactional
    public List<ReceiptResponse> issue(IssueReceiptsRequest request) {
        List<ReceiptResponse> issued = issueMissing(request);
        if (issued.isEmpty()) {
            throw new BusinessRuleException("Todos los vencimientos de la factura ya tienen recibo.");
        }
        return issued;
    }

    List<ReceiptResponse> issueMissing(IssueReceiptsRequest request) {
        UUID companyId = companyProvider.requireCompanyId();
        List<DocumentDueDate> schedule = dueDates.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumber(
                companyId, request.documentId());
        if (schedule.isEmpty()) {
            throw new BusinessRuleException("Genera primero los vencimientos de la factura.");
        }
        List<Receipt> live = repository.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(companyId, request.documentId())
                .stream().filter(receipt -> receipt.getStatus() != ReceiptStatus.CANCELLED).toList();
        int year = LocalDate.now().getYear();
        String currency = request.currencyCode().trim().toUpperCase(Locale.ROOT);
        List<Receipt> issued = new ArrayList<>();
        for (DocumentDueDate dueDate : schedule) {
            List<Receipt> own = live.stream().filter(receipt -> dueDate.getId().equals(receipt.getDueDateId())).toList();
            // Si su recibo se anuló después de cobrar una parte, el nuevo es solo por lo que falta.
            BigDecimal missing = dueDate.getAmount().subtract(own.stream().map(Receipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            if (dueDate.getStatus() == DueDateStatus.PAID || dueDate.getStatus() == DueDateStatus.CANCELLED
                    || missing.signum() <= 0 || own.stream().anyMatch(receipt -> receipt.getPartialOfId() == null)) {
                continue;
            }
            issued.add(repository.save(new Receipt(companyId, numbering.nextReceiptNumber(companyId, year), dueDate,
                    request.customerId(), normalize(request.customerCode()), request.customerName().trim(),
                    request.documentNumber().trim(), currency, missing)));
        }
        return issued.stream().map(ReceiptResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Page<ReceiptResponse> search(ReceiptStatus status, UUID customerId, LocalDate dueFrom, LocalDate dueTo,
                                        boolean available, String query, Pageable pageable) {
        if (dueFrom != null && dueTo != null && dueTo.isBefore(dueFrom)) {
            throw new BusinessRuleException("El final del intervalo de búsqueda no puede ser anterior al inicio.");
        }
        UUID companyId = companyProvider.requireCompanyId();
        String normalizedQuery = normalize(query);
        return repository.search(companyId, status != null, status, customerId != null, customerId,
                        dueFrom != null, dueFrom, dueTo != null, dueTo, available, normalizedQuery != null,
                        normalizedQuery == null ? "" : normalizedQuery, pageable)
                .map(ReceiptResponse::from);
    }

    @Transactional(readOnly = true)
    public List<ReceiptResponse> findByDocument(UUID documentId) {
        return repository.findAllByCompanyIdAndDocumentIdOrderByInstallmentNumberAsc(
                companyProvider.requireCompanyId(), documentId).stream().map(ReceiptResponse::from).toList();
    }

    /** Cobra un recibo entero o, si se indica un importe menor, solo esa parte. */
    @Transactional
    public ReceiptOperationResponse collect(UUID id, CollectReceiptRequest request) {
        Receipt receipt = require(id);
        return settle(List.of(receipt), new PaymentRequest(request.amount() == null ? receipt.getAmount() : request.amount(),
                request.collectionDate(), request.method(), request.cashSessionId(), request.notes()));
    }

    /** Un solo pago del cliente para varios recibos, del más antiguo al más reciente. */
    @Transactional
    public ReceiptOperationResponse collectSeveral(List<UUID> ids, PaymentRequest payment) {
        List<Receipt> selected = repository.findAllByCompanyIdAndIdIn(companyProvider.requireCompanyId(), ids).stream()
                .sorted(Comparator.comparing(Receipt::getDueDate).thenComparing(Receipt::getReceiptNumber)).toList();
        if (selected.size() != Set.copyOf(ids).size()) {
            throw new BusinessRuleException("Alguno de los recibos no existe en la empresa activa.");
        }
        if (selected.stream().map(receipt -> List.of(receipt.getCustomerId(), receipt.getCurrencyCode())).distinct().count() > 1) {
            throw new BusinessRuleException("Los recibos tienen que ser del mismo cliente y moneda.");
        }
        return settle(selected, payment);
    }

    private ReceiptOperationResponse settle(List<Receipt> selected, PaymentRequest payment) {
        List<Receipt> changed = distribute(selected, payment);
        boolean updated = tracker.refreshInvoices(companyProvider.requireCompanyId(), changed);
        return new ReceiptOperationResponse(changed.stream().map(ReceiptResponse::from).toList(), updated);
    }

    static void validate(PaymentRequest payment) {
        if (payment.collectionDate().isAfter(LocalDate.now().plusDays(1))) {
            throw new BusinessRuleException("La fecha de cobro no puede ser futura.");
        }
        if (payment.cashSessionId() != null && payment.method() != CollectionMethod.CASH) {
            throw new BusinessRuleException("Solo los cobros en efectivo se anotan en una caja.");
        }
    }

    /** Reparte el pago por orden. El recibo al que no llega se cobra en parte y conserva pendiente el resto. */
    List<Receipt> distribute(List<Receipt> ordered, PaymentRequest payment) {
        validate(payment);
        BigDecimal total = ordered.stream().map(Receipt::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (payment.amount().subtract(total).compareTo(CENT_TOLERANCE) > 0) {
            throw new BusinessRuleException("El importe supera lo pendiente: " + DocumentCollectionService.money(total) + " "
                    + ordered.getFirst().getCurrencyCode() + ".");
        }
        BigDecimal left = payment.amount();
        List<Receipt> changed = new ArrayList<>();
        try {
            for (Receipt receipt : ordered) {
                if (left.compareTo(CENT_TOLERANCE) <= 0) break;
                Receipt paid = receipt;
                if (receipt.getAmount().subtract(left).compareTo(CENT_TOLERANCE) > 0) {
                    paid = receipt.split(numbering.nextReceiptNumber(receipt.getCompanyId(), LocalDate.now().getYear()), left);
                    paid.collect(payment.collectionDate(), payment.method(), normalize(payment.notes()));
                    paid = repository.save(paid);
                    changed.add(paid);
                    changed.add(receipt);
                } else {
                    receipt.collect(payment.collectionDate(), payment.method(), normalize(payment.notes()));
                    changed.add(receipt);
                }
                if (payment.cashSessionId() != null) {
                    cashService.recordReceiptCollection(paid.getCompanyId(), payment.cashSessionId(), paid);
                }
                left = left.subtract(paid.getAmount());
            }
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        changed.forEach(tracker::refreshDueDate);
        return changed;
    }

    /** Devolución de un recibo cobrado o presentado al banco. La factura vuelve a estar pendiente. */
    @Transactional
    public ReceiptOperationResponse returnReceipt(UUID id, ReturnReceiptRequest request) {
        return change(id, receipt -> {
            receipt.markReturned(request.returnDate(), request.reason().trim());
            if (receipt.getRemittanceId() != null) {
                remittances.findByIdAndCompanyId(receipt.getRemittanceId(), receipt.getCompanyId())
                        .ifPresent(remittance -> {
                            var previousStatus = remittance.getStatus();
                            remittance.registerReturn();
                            audit.record("RETURN", remittance, previousStatus,
                                    repository.findAllByCompanyIdAndRemittanceIdOrderByDueDateAscReceiptNumberAsc(
                                            receipt.getCompanyId(), remittance.getId()).size());
                        });
            }
        });
    }

    @Transactional
    public ReceiptOperationResponse reopen(UUID id, ReopenReceiptRequest request) {
        return change(id, receipt -> receipt.reopen(request == null ? null : request.newDueDate()));
    }

    @Transactional
    public ReceiptOperationResponse cancel(UUID id) {
        return change(id, receipt -> {
            receipt.cancel();
            if (receipt.getPartialOfId() == null) return;
            // Una parte anulada vuelve a su recibo; si ese ya se cobró, su importe se quedaría sin recibo.
            repository.findByIdAndCompanyId(receipt.getPartialOfId(), receipt.getCompanyId())
                    .filter(main -> main.getStatus() != ReceiptStatus.CANCELLED).ifPresent(main -> {
                        if (main.getStatus() != ReceiptStatus.PENDING || main.getRemittanceId() != null) {
                            throw new IllegalStateException("El resto de este recibo ya está cobrado o en el banco. Vuelve a poner esta parte al cobro en lugar de anularla.");
                        }
                        main.absorb(receipt);
                    });
        });
    }

    private ReceiptOperationResponse change(UUID id, Consumer<Receipt> operation) {
        UUID companyId = companyProvider.requireCompanyId();
        Receipt receipt = require(id);
        try {
            operation.accept(receipt);
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        tracker.refreshDueDate(receipt);
        boolean invoiceUpdated = tracker.refreshInvoices(companyId, List.of(receipt));
        return new ReceiptOperationResponse(List.of(ReceiptResponse.from(receipt)), invoiceUpdated);
    }

    private Receipt require(UUID id) {
        return repository.findByIdAndCompanyId(id, companyProvider.requireCompanyId())
                .orElseThrow(() -> new ResourceNotFoundException("Recibo", id));
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
