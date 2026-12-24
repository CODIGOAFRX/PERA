package com.peraerp.sales.billing;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import com.peraerp.sales.billing.BillingDtos.*;
import com.peraerp.sales.config.CurrentCompanyProvider;
import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.document.CommercialDocumentRepository;
import com.peraerp.sales.document.DocumentLine;
import com.peraerp.sales.document.DocumentResponse;
import com.peraerp.sales.document.DocumentService;
import com.peraerp.sales.document.DocumentStatus;
import com.peraerp.sales.document.DocumentType;
import com.peraerp.sales.document.MonetaryRounding;
import com.peraerp.sales.integration.InvoiceRouting;
import com.peraerp.sales.masterdata.SalesMasterDataService;
import com.peraerp.sales.numbering.NumberingScheme;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Facturación automática: propone las facturas de los albaranes pendientes según el calendario y la agrupación de
 * cada cliente. Propone, no expide sola: una factura no se puede deshacer y la decide una persona.
 */
@Service
public class BillingService {
    private final BillingCalendarRepository calendars;
    private final CustomerBillingRuleRepository rules;
    private final CommercialDocumentRepository repository;
    private final DocumentService documents;
    private final CurrentCompanyProvider company;
    private final SalesMasterDataService masterData;
    private final InvoiceRouting routing;

    public BillingService(BillingCalendarRepository calendars, CustomerBillingRuleRepository rules,
                          CommercialDocumentRepository repository, DocumentService documents,
                          CurrentCompanyProvider company, SalesMasterDataService masterData, InvoiceRouting routing) {
        this.calendars = calendars; this.rules = rules; this.repository = repository;
        this.documents = documents; this.company = company; this.masterData = masterData; this.routing = routing;
    }

    @Transactional(readOnly = true)
    public List<CalendarResponse> calendars() {
        return calendars.findAllByCompanyIdOrderByName(company.requireCompanyId()).stream().map(CalendarResponse::from).toList();
    }

    @Transactional
    public CalendarResponse saveCalendar(UUID id, CalendarRequest request) {
        UUID companyId = company.requireCompanyId();
        boolean week = request.weekDays() != null && !request.weekDays().isEmpty();
        boolean month = request.monthDays() != null && !request.monthDays().isEmpty();
        if (week == month) throw new BusinessRuleException("Elige días de la semana o días del mes, no los dos.");
        String name = request.name().trim();
        if (calendars.findAllByCompanyIdOrderByName(companyId).stream()
                .anyMatch(other -> !other.getId().equals(id) && other.getName().equalsIgnoreCase(name))) {
            throw new BusinessRuleException("Ya hay un calendario con el nombre " + name + ".");
        }
        BillingCalendar calendar = id == null ? new BillingCalendar(companyId) : requireCalendar(id, companyId);
        calendar.update(name, request.weekDays(), request.monthDays(), request.active());
        return CalendarResponse.from(calendars.save(calendar));
    }

    @Transactional(readOnly = true)
    public List<RuleResponse> rules() {
        return rules.findAllByCompanyId(company.requireCompanyId()).stream().map(RuleResponse::from).toList();
    }

    @Transactional
    public RuleResponse saveRule(UUID customerId, RuleRequest request) {
        UUID companyId = company.requireCompanyId();
        masterData.requireActiveCustomer(customerId);
        if (request.calendarId() != null) requireCalendar(request.calendarId(), companyId);
        CustomerBillingRule rule = rules.findByCompanyIdAndCustomerId(companyId, customerId)
                .orElseGet(() -> new CustomerBillingRule(companyId, customerId));
        rule.update(request.calendarId(), request.grouping());
        return RuleResponse.from(rules.save(rule));
    }

    /** Qué calendarios tienen albaranes que ya tocaba facturar. Un día que nadie entró no se pierde: siguen saliendo. */
    @Transactional(readOnly = true)
    public List<Pending> pending() {
        UUID companyId = company.requireCompanyId();
        LocalDate yesterday = LocalDate.now().minusDays(1);
        Map<UUID, BillingCalendar> active = activeCalendars(companyId);
        Map<UUID, CustomerBillingRule> byCustomer = rulesByCustomer(companyId);
        Map<UUID, List<LocalDate>> dates = new HashMap<>();
        for (CommercialDocumentRepository.BillableDate note : repository.findBillableDates(companyId)) {
            dates.computeIfAbsent(calendarOf(note.getCustomerId(), byCustomer, active), id -> new ArrayList<>()).add(note.getIssueDate());
        }
        List<Pending> result = new ArrayList<>();
        for (BillingCalendar calendar : active.values()) {
            LocalDate through = calendar.lastBillingDay(yesterday);
            List<LocalDate> notes = dates.getOrDefault(calendar.getId(), List.of());
            result.add(new Pending(calendar.getId(), calendar.getName(), through,
                    notes.stream().filter(date -> !date.isAfter(through)).count(), notes.size()));
        }
        result.add(new Pending(null, null, null, 0, dates.getOrDefault(null, List.of()).size()));
        return result;
    }

    @Transactional // No es de solo lectura: puede crear la serie predeterminada de facturas.
    public List<Group> preview(PreviewRequest request) {
        UUID companyId = company.requireCompanyId();
        LocalDate today = LocalDate.now();
        if (request.invoiceDate().isAfter(today)) throw new BusinessRuleException("La fecha de factura no puede ser futura.");
        LocalDate last = request.through() == null || request.through().isAfter(request.invoiceDate())
                ? request.invoiceDate() : request.through();
        Map<UUID, BillingCalendar> active = activeCalendars(companyId);
        Map<UUID, CustomerBillingRule> byCustomer = rulesByCustomer(companyId);
        List<CommercialDocument> notes = repository.findBillable(companyId, last).stream().filter(note -> {
            UUID calendarId = calendarOf(note.getCustomerId(), byCustomer, active);
            if (calendarId == null) return request.withoutCalendar();
            return request.calendarIds().contains(calendarId) && (request.through() != null
                    || !note.getIssueDate().isAfter(active.get(calendarId).lastBillingDay(today.minusDays(1))));
        }).toList();
        Function<CommercialDocument, NumberingScheme> series = seriesResolver();
        Map<UUID, Boolean> identified = new HashMap<>();
        return BillingGroups.of(notes, series, note -> request.grouping() != null ? request.grouping()
                        : byCustomer.containsKey(note.getCustomerId()) ? byCustomer.get(note.getCustomerId()).getGrouping()
                        : BillingGrouping.DOCUMENT)
                .stream().map(group -> proposal(group, series.apply(group.getFirst()), request.invoiceDate(), identified)).toList();
    }

    /** Expide una de las facturas propuestas. Cada una va en su transacción: si una falla, las demás siguen. */
    @Transactional
    public DocumentResponse issue(IssueRequest request) {
        UUID companyId = company.requireCompanyId();
        if (request.invoiceDate().isAfter(LocalDate.now())) throw new BusinessRuleException("La fecha de factura no puede ser futura.");
        if (new HashSet<>(request.documentIds()).size() != request.documentIds().size()) throw new BusinessRuleException("Hay albaranes repetidos.");
        List<CommercialDocument> notes = repository.lockAll(companyId, request.documentIds());
        if (notes.size() != request.documentIds().size()) throw new BusinessRuleException("Alguno de los albaranes no existe en la empresa activa.");
        for (CommercialDocument note : notes) {
            if (note.getType() != DocumentType.DELIVERY_NOTE || note.getStatus() != DocumentStatus.CONFIRMED) {
                throw new BusinessRuleException("El documento " + note.getDocumentNumber() + " no es un albarán pendiente de facturar. Puede que ya se haya facturado.");
            }
            if (note.getIssueDate().isAfter(request.invoiceDate())) {
                throw new BusinessRuleException("El albarán " + note.getDocumentNumber() + " es posterior a la fecha de la factura.");
            }
        }
        Function<CommercialDocument, NumberingScheme> series = seriesResolver();
        if (BillingGroups.of(notes, series, note -> BillingGrouping.CUSTOMER).size() != 1) {
            throw new BusinessRuleException("Estos albaranes no pueden ir en la misma factura: cambia el cliente, el NIF, la moneda, "
                    + "la forma de pago, el comercial, la serie o el mes.");
        }
        notes = notes.stream().sorted(Comparator.comparing(CommercialDocument::getIssueDate)
                .thenComparing(CommercialDocument::getDocumentNumber)).toList();
        return documents.invoiceDeliveryNotes(notes, series.apply(notes.getFirst()), request.invoiceDate(), request.bankId());
    }

    private Group proposal(List<CommercialDocument> notes, NumberingScheme series, LocalDate requestedDate,
                           Map<UUID, Boolean> identified) {
        CommercialDocument last = notes.getLast();
        LocalDate date = series.options().sameDateAsSource() ? last.getIssueDate() : requestedDate;
        // Se suma por líneas, como hará la factura: sumar totales ya redondeados puede bailar un céntimo.
        boolean zero = series.options().zeroAmounts();
        BigDecimal net = zero ? BigDecimal.ZERO : sum(notes, DocumentLine::getNetAmount);
        BigDecimal tax = zero ? BigDecimal.ZERO : sum(notes, DocumentLine::getTaxAmount);
        List<Warning> warnings = new ArrayList<>();
        if (net.add(tax).signum() == 0) warnings.add(Warning.ZERO_TOTAL);
        if (notes.stream().allMatch(note -> note.getCustomerTaxIdSnapshot() == null || note.getCustomerTaxIdSnapshot().isBlank())
                && !identified.computeIfAbsent(last.getCustomerId(), this::hasTaxId)) {
            warnings.add(Warning.MISSING_TAX_ID);
        }
        if (routing.rejectsFullInvoice(last.getCompanyId(), series.getId(), date)) warnings.add(Warning.SIMPLIFIED_SERIES);
        // A una empresa se le factura antes del día 16 del mes siguiente (arts. 11 y 13 del RD 1619/2012).
        if (!date.isBefore(last.getIssueDate().plusMonths(1).withDayOfMonth(16))) warnings.add(Warning.LATE);
        return new Group(last.getCustomerId(), last.getCustomerCodeSnapshot(), last.getCustomerNameSnapshot(),
                last.getCurrency(), date, series.getName(), net, tax, net.add(tax), notes.stream().map(Note::from).toList(), warnings);
    }

    /** Al expedir se toma el NIF de la ficha si el albarán no lo tenía, así que solo falta si tampoco está allí. */
    private boolean hasTaxId(UUID customerId) {
        try {
            String taxId = masterData.requireActiveCustomer(customerId).taxId();
            return taxId != null && !taxId.isBlank();
        } catch (RuntimeException unavailable) {
            return false; // No impide preparar las demás; al expedir se dirá el motivo.
        }
    }

    private static BigDecimal sum(List<CommercialDocument> notes, Function<DocumentLine, BigDecimal> amount) {
        return MonetaryRounding.round(notes.stream().flatMap(note -> note.getLines().stream()).map(amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private Function<CommercialDocument, NumberingScheme> seriesResolver() {
        Map<UUID, NumberingScheme> cache = new HashMap<>();
        return note -> {
            if (!cache.containsKey(note.getNumberingSchemeId())) cache.put(note.getNumberingSchemeId(), documents.invoiceSeriesOf(note));
            return cache.get(note.getNumberingSchemeId());
        };
    }

    private Map<UUID, BillingCalendar> activeCalendars(UUID companyId) {
        Map<UUID, BillingCalendar> active = new LinkedHashMap<>();
        calendars.findAllByCompanyIdOrderByName(companyId).stream().filter(BillingCalendar::isActive)
                .forEach(calendar -> active.put(calendar.getId(), calendar));
        return active;
    }

    private Map<UUID, CustomerBillingRule> rulesByCustomer(UUID companyId) {
        return rules.findAllByCompanyId(companyId).stream()
                .collect(Collectors.toMap(CustomerBillingRule::getCustomerId, Function.identity()));
    }

    /** Un calendario desactivado cuenta como sin calendario: si no, sus albaranes no saldrían en ningún sitio. */
    private static UUID calendarOf(UUID customerId, Map<UUID, CustomerBillingRule> byCustomer, Map<UUID, BillingCalendar> active) {
        CustomerBillingRule rule = byCustomer.get(customerId);
        return rule != null && active.containsKey(rule.getCalendarId()) ? rule.getCalendarId() : null;
    }

    private BillingCalendar requireCalendar(UUID id, UUID companyId) {
        return calendars.findByIdAndCompanyId(id, companyId).orElseThrow(() -> new ResourceNotFoundException("Calendario", id));
    }
}
