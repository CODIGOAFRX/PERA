package com.peraerp.sales.document;

import com.peraerp.sales.numbering.NumberingScheme;
import com.peraerp.sales.numbering.NumberingSchemeRepository;
import com.peraerp.sales.numbering.SeriesOptions;

import com.peraerp.platform.domain.BusinessRuleException;
import com.peraerp.platform.domain.ResourceNotFoundException;
import com.peraerp.sales.config.CurrentCompanyProvider;
import com.peraerp.sales.currency.DocumentCurrencyService;
import com.peraerp.sales.currency.DocumentCurrencySnapshot;
import com.peraerp.sales.outbox.DomainEventRecorder;
import com.peraerp.sales.masterdata.CustomerSnapshot;
import com.peraerp.sales.masterdata.ResolvedDocumentLine;
import com.peraerp.sales.masterdata.SalesMasterDataService;
import com.peraerp.sales.verifactu.VerifactuIssuanceService;
import com.peraerp.sales.verifactu.domain.InvoiceKind;
import com.peraerp.sales.verifactu.domain.RectificationType;
import com.peraerp.sales.verifactu.domain.TaxIdentificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.Locale;

@Service
public class DocumentService {
    private final CommercialDocumentRepository repository;
    private final DocumentNumberGenerator numberGenerator;
    private final DocumentAmountsCalculator calculator;
    private final CurrentCompanyProvider companyProvider;
    private final DomainEventRecorder events;
    private final DocumentCurrencyService currencyService;
    private final SalesMasterDataService masterDataService;
    private final VerifactuIssuanceService verifactuIssuance;
    private final CreditRiskService creditRisk;
    private final NumberingSchemeRepository numberingSchemes;

    public DocumentService(CommercialDocumentRepository repository, DocumentNumberGenerator numberGenerator,
                           DocumentAmountsCalculator calculator, CurrentCompanyProvider companyProvider,
                           DomainEventRecorder events, DocumentCurrencyService currencyService,
                           SalesMasterDataService masterDataService, VerifactuIssuanceService verifactuIssuance,
                           CreditRiskService creditRisk, NumberingSchemeRepository numberingSchemes) {
        this.repository=repository; this.numberGenerator=numberGenerator; this.calculator=calculator;
        this.companyProvider=companyProvider; this.events=events; this.currencyService=currencyService;
        this.masterDataService=masterDataService; this.verifactuIssuance=verifactuIssuance; this.creditRisk=creditRisk;
        this.numberingSchemes=numberingSchemes;
    }

    @Transactional
    public DocumentResponse create(CreateDocumentRequest request) { return create(request, false); }

    /** {@code riskAcknowledged}: the user has seen and accepted the customer's credit risk warning. */
    @Transactional
    public DocumentResponse create(CreateDocumentRequest request, boolean riskAcknowledged) { return create(request, riskAcknowledged, null); }

    @Transactional
    public DocumentResponse create(CreateDocumentRequest request, boolean riskAcknowledged, UUID bankId) {
        UUID companyId = companyProvider.requireCompanyId();
        CustomerSnapshot customer = masterDataService.requireActiveCustomer(request.customerId());
        String currency = request.currency() == null ? "EUR" : request.currency().trim().toUpperCase(Locale.ROOT);
        for (var line : request.lines()) {
            if (line.unitPrice().signum()<0 && (request.type()!=DocumentType.RECTIFYING_INVOICE
                    || request.rectificationType()!=RectificationType.DIFFERENCES || line.productId()!=null))
                throw new BusinessRuleException("Solo una línea libre de rectificación por diferencias admite un precio negativo.");
        }
        List<ResolvedDocumentLine> resolvedLines = request.lines().stream()
                .map(line -> masterDataService.resolveLine(customer.id(), line, request.issueDate(), currency))
                .toList();
        NumberingScheme series = numberGenerator.resolveScheme(companyId, request.type(), request.numberingSchemeId());
        String number = numberFor(companyId, series, request);
        CommercialDocument document = new CommercialDocument(companyId, number, request.type(), customer.id(),
                customer.code(), customer.legalName(), request.issueDate(), request.dueDate(), currency,
                null, request.paymentMethodId(), request.notes());
        var salesperson = masterDataService.resolveSalesperson(request.salespersonId(), customer);
        if (salesperson != null) {
            document.assignSalesperson(salesperson.id(), salesperson.name());
        }
        for (ResolvedDocumentLine line : resolvedLines) {
            document.addLine(toLine(line));
        }
        document.recalculate(calculator);
        document.assignSeries(series.getId());
        if (series.options().zeroAmounts()) document.zeroAmounts(calculator);
        document.assignBillingReference(request.billingReference());
        document.applyCustomerContactSnapshot(customer.email(), customer.details() == null ? null : customer.details().postalAddress());
        document.applyCustomerTaxSnapshot(customer.taxId(), customer.taxIdentificationType(),
                customer.taxCountryCode());
        DocumentCurrencySnapshot currencySnapshot = currencyService.resolve(document.getCurrency(), request.issueDate());
        document.applyCurrencySnapshot(currencySnapshot.baseCurrency(), currencySnapshot.exchangeRate(),
                currencySnapshot.rateDate(), currencySnapshot.source());
        // A draft commits nothing yet: its risk is checked when it is confirmed.
        if (request.confirm() && CreditRiskService.CHECKED_TYPES.contains(request.type()) && series.options().countsForRisk()) {
            creditRisk.enforce(creditRisk.assess(companyId, customer, document.getBaseTotalAmount()), riskAcknowledged);
        }
        if (request.type().isInvoice()) {
            applyFiscalClassification(document, request.invoiceKind(), request.rectificationType(), request.rectifiedDocumentId());
        }
        if (document.getType().isInvoice()) document.selectBank(bankId);
        if (request.confirm()) document.confirm();
        document = repository.save(document);
        if (document.isIssued()) {
            verifactuIssuance.recordIssuance(document);
        }
        events.record("CommercialDocument", document.getId(), "DocumentCreated",
                Map.of("documentId", document.getId(), "number", document.getDocumentNumber(), "type", document.getType(),
                        "total", document.getTotalAmount(), "companyId", companyId));
        return DocumentResponse.from(document);
    }

    /** Preview for the document form; the amount is in the document currency. */
    @Transactional(readOnly = true)
    public CreditRiskService.Assessment previewCreditRisk(UUID customerId, BigDecimal amount, String currency, LocalDate date) {
        UUID companyId = companyProvider.requireCompanyId();
        CustomerSnapshot customer = masterDataService.requireActiveCustomer(customerId);
        String code = currency == null || currency.isBlank() ? "EUR" : currency.trim().toUpperCase(Locale.ROOT);
        DocumentCurrencySnapshot rate = currencyService.resolve(code, date == null ? LocalDate.now() : date);
        BigDecimal base = MonetaryRounding.round((amount == null ? BigDecimal.ZERO : amount).multiply(rate.exchangeRate()));
        return creditRisk.assess(companyId, customer, base);
    }

    @Transactional(readOnly = true)
    public DocumentResponse findById(UUID id) { return DocumentResponse.from(requireDocument(id)); }

    @Transactional(readOnly = true)
    public Page<DocumentResponse> search(String query, DocumentType type, DocumentStatus status, UUID customerId,
                                          LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        String normalizedQuery = query == null ? "" : query.trim();
        return repository.search(companyProvider.requireCompanyId(), normalizedQuery, type, status, customerId,
                        fromDate, toDate, pageable)
                .map(DocumentResponse::from);
    }

    /**
     * Confirms a draft saved without "confirm on save". An invoice is issued at this point and gets its
     * Veri*Factu record, exactly as when it is confirmed on creation. Quotes are sent from the quotes flow.
     */
    @Transactional
    public DocumentResponse confirmDraft(UUID id, boolean riskAcknowledged) { return confirmDraft(id, riskAcknowledged, null); }

    @Transactional
    public DocumentResponse confirmDraft(UUID id, boolean riskAcknowledged, UUID bankId) {
        UUID companyId = companyProvider.requireCompanyId();
        CommercialDocument document = requireDocument(id);
        if (document.getStatus() != DocumentStatus.DRAFT) {
            throw new BusinessRuleException("Solo se pueden confirmar documentos en borrador.");
        }
        if (document.getType() == DocumentType.QUOTE) {
            throw new BusinessRuleException("Los presupuestos se envían desde Presupuestos.");
        }
        if (CreditRiskService.CHECKED_TYPES.contains(document.getType()) && seriesOf(document).options().countsForRisk()) {
            CustomerSnapshot customer = masterDataService.requireActiveCustomer(document.getCustomerId());
            creditRisk.enforce(creditRisk.assess(companyId, customer, document.getBaseTotalAmount()), riskAcknowledged);
        }
        if (bankId != null && document.getType().isInvoice()) document.selectBank(bankId);
        refreshMissingCustomerTax(document);
        document.confirm();
        document = repository.save(document);
        if (document.isIssued()) {
            verifactuIssuance.recordIssuance(document);
        }
        events.record("CommercialDocument", document.getId(), "DocumentConfirmed",
                Map.of("documentId", document.getId(), "number", document.getDocumentNumber(), "type", document.getType(),
                        "total", document.getTotalAmount(), "companyId", companyId));
        return DocumentResponse.from(document);
    }

    /**
     * Una factura que se expide desde un borrador o un albarán lleva los datos fiscales del cliente de cuando
     * se creó. Si entonces no tenía NIF y se ha completado después en su ficha, se toma el de ahora: si no, la
     * factura no se podría expedir aunque el cliente ya esté bien.
     */
    private void refreshMissingCustomerTax(CommercialDocument document) {
        if (!document.getType().isInvoice() || (document.getCustomerTaxIdSnapshot() != null && !document.getCustomerTaxIdSnapshot().isBlank())) {
            return;
        }
        CustomerSnapshot customer = masterDataService.requireActiveCustomer(document.getCustomerId());
        if (customer.taxId() != null && !customer.taxId().isBlank()) {
            document.applyCustomerTaxSnapshot(customer.taxId(), customer.taxIdentificationType(), customer.taxCountryCode());
        }
    }

    @Transactional
    public DocumentResponse convert(UUID sourceId) { return convert(sourceId, false); }

    @Transactional
    public DocumentResponse convert(UUID sourceId, boolean riskAcknowledged) { return convert(sourceId, riskAcknowledged, null); }

    @Transactional
    public DocumentResponse convert(UUID sourceId, boolean riskAcknowledged, UUID bankId) {
        UUID companyId = companyProvider.requireCompanyId();
        CommercialDocument source = requireDocument(sourceId);
        if (source.getType() == DocumentType.QUOTE) {
            source.expireQuoteIfDue(LocalDate.now());
        }
        if (source.getStatus() != DocumentStatus.CONFIRMED) {
            throw new BusinessRuleException("Solo se pueden convertir documentos confirmados.");
        }
        if (source.getType() == DocumentType.QUOTE && source.getQuoteStatus() != QuoteStatus.ACCEPTED) {
            throw new BusinessRuleException("El presupuesto debe estar aceptado antes de convertirlo.");
        }
        DocumentType targetType = switch (source.getType()) {
            case QUOTE -> DocumentType.DELIVERY_NOTE;
            case DELIVERY_NOTE, SALES_ORDER -> DocumentType.INVOICE;
            default -> throw new BusinessRuleException("El tipo de documento no admite conversión.");
        };
        SeriesOptions sourceSeries = seriesOf(source).options();
        NumberingScheme targetSeries = targetSeries(companyId, sourceSeries, targetType);
        SeriesOptions targetOptions = targetSeries.options();
        LocalDate issueDate = targetOptions.sameDateAsSource() ? source.getIssueDate() : LocalDate.now();
        String number = targetOptions.sameNumberAsSource()
                ? requireFreeNumber(companyId, targetType, source.getDocumentNumber())
                : numberGenerator.next(companyId, targetSeries, issueDate);
        CommercialDocument target = new CommercialDocument(companyId,
                number, targetType, source.getCustomerId(),
                source.getCustomerCodeSnapshot(), source.getCustomerNameSnapshot(), issueDate, source.getDueDate(),
                source.getCurrency(), source.getId(), source.getPaymentMethodId(),
                sourceSeries.carriesNotes() ? source.getNotes() : null);
        target.assignSeries(targetSeries.getId());
        // La venta sigue siendo del mismo comercial al pasar de presupuesto a albarán y de albarán a factura.
        target.assignSalesperson(source.getSalespersonId(), source.getSalespersonName());
        target.assignBillingReference(source.getBillingReference());
        for (DocumentLine line : source.getLines()) {
            target.addLine(line.copySnapshot());
        }
        target.recalculate(calculator);
        if (targetOptions.zeroAmounts()) target.zeroAmounts(calculator);
        target.applyCustomerContactSnapshot(source.getCustomerEmailSnapshot(), source.getCustomerAddressSnapshot());
        target.applyCustomerTaxSnapshot(source.getCustomerTaxIdSnapshot(),
                source.getCustomerTaxIdentificationTypeSnapshot(), source.getCustomerTaxCountrySnapshot());
        target.applyCurrencySnapshot(source.getBaseCurrency(), source.getExchangeRate(), source.getExchangeRateDate(),
                source.getExchangeRateSource());
        // A quote becomes a new commitment; a delivery note was already checked when it was created.
        if (source.getType() == DocumentType.QUOTE && targetOptions.countsForRisk()) {
            CustomerSnapshot customer = masterDataService.requireActiveCustomer(source.getCustomerId());
            creditRisk.enforce(creditRisk.assess(companyId, customer, target.getBaseTotalAmount()), riskAcknowledged);
        }
        refreshMissingCustomerTax(target);
        if (targetType.isInvoice()) target.selectBank(bankId);
        target.confirm();
        target = repository.save(target);
        source.markConvertedTo(target.getId());
        if (target.isIssued()) {
            verifactuIssuance.recordIssuance(target);
        }
        events.record("CommercialDocument", target.getId(), "DocumentConverted",
                Map.of("sourceDocumentId", sourceId, "targetDocumentId", target.getId(), "targetType", targetType,
                        "companyId", companyId, "total", target.getTotalAmount()));
        return DocumentResponse.from(target);
    }

    /** Serie de la factura en la que acabaría un albarán. Crea la predeterminada si la empresa aún no tiene. */
    @Transactional
    public NumberingScheme invoiceSeriesOf(CommercialDocument note) {
        return targetSeries(note.getCompanyId(), seriesOf(note).options(), DocumentType.INVOICE);
    }

    /**
     * Expide una factura con varios albaranes, ordenados por fecha. Quien llama ya ha comprobado que pueden ir juntos;
     * los datos del cliente son los del albarán más reciente. El riesgo ya se miró al hacer cada albarán.
     */
    @Transactional
    public DocumentResponse invoiceDeliveryNotes(List<CommercialDocument> notes, NumberingScheme series,
                                                 LocalDate requestedDate, UUID bankId) {
        CommercialDocument first = notes.getFirst();
        CommercialDocument last = notes.getLast();
        UUID companyId = last.getCompanyId();
        SeriesOptions options = series.options();
        LocalDate issueDate = options.sameDateAsSource() ? last.getIssueDate() : requestedDate;
        String number = options.sameNumberAsSource()
                ? requireFreeNumber(companyId, DocumentType.INVOICE, last.getDocumentNumber())
                : numberGenerator.next(companyId, series, issueDate);
        // Vence con el último albarán, pero nunca antes de la propia factura.
        LocalDate dueDate = notes.stream().map(CommercialDocument::getDueDate).filter(java.util.Objects::nonNull)
                .max(LocalDate::compareTo).map(due -> due.isBefore(issueDate) ? issueDate : due).orElse(null);
        String text = String.join("\n", notes.stream().filter(note -> seriesOf(note).options().carriesNotes())
                .map(CommercialDocument::getNotes).filter(note -> note != null && !note.isBlank()).distinct().toList());
        // El origen es un albarán, así que el almacén no vuelve a descontar la mercancía.
        CommercialDocument invoice = new CommercialDocument(companyId, number, DocumentType.INVOICE, last.getCustomerId(),
                last.getCustomerCodeSnapshot(), last.getCustomerNameSnapshot(), issueDate, dueDate, last.getCurrency(),
                first.getId(), last.getPaymentMethodId(), text.isEmpty() ? null : text);
        invoice.assignSeries(series.getId());
        invoice.assignSalesperson(last.getSalespersonId(), last.getSalespersonName());
        if (notes.stream().map(CommercialDocument::getBillingReference).distinct().count() == 1) {
            invoice.assignBillingReference(last.getBillingReference());
        }
        for (CommercialDocument note : notes) {
            String label = "Albarán " + note.getDocumentNumber() + " · "
                    + java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy").format(note.getIssueDate())
                    + (note.getBillingReference() == null ? "" : " · " + note.getBillingReference());
            for (DocumentLine line : note.getLines()) invoice.addLine(line.copyFrom(label));
        }
        invoice.recalculate(calculator);
        if (options.zeroAmounts()) invoice.zeroAmounts(calculator);
        invoice.applyCustomerContactSnapshot(last.getCustomerEmailSnapshot(), last.getCustomerAddressSnapshot());
        CommercialDocument identified = notes.reversed().stream()
                .filter(note -> note.getCustomerTaxIdSnapshot() != null && !note.getCustomerTaxIdSnapshot().isBlank()).findFirst().orElse(last);
        invoice.applyCustomerTaxSnapshot(identified.getCustomerTaxIdSnapshot(),
                identified.getCustomerTaxIdentificationTypeSnapshot(), identified.getCustomerTaxCountrySnapshot());
        invoice.applyCurrencySnapshot(last.getBaseCurrency(), last.getExchangeRate(), last.getExchangeRateDate(), last.getExchangeRateSource());
        refreshMissingCustomerTax(invoice);
        invoice.selectBank(bankId);
        invoice.confirm();
        CommercialDocument saved = repository.save(invoice);
        notes.forEach(note -> note.markConvertedTo(saved.getId()));
        verifactuIssuance.recordIssuance(saved);
        events.record("CommercialDocument", saved.getId(), "DocumentConverted",
                Map.of("sourceDocumentId", first.getId(), "sourceDocumentIds", notes.stream().map(CommercialDocument::getId).toList(),
                        "targetDocumentId", saved.getId(), "targetType", DocumentType.INVOICE, "companyId", companyId,
                        "total", saved.getTotalAmount()));
        return DocumentResponse.from(saved);
    }

    /** Documentos de los que viene este, hasta el primero: factura, albaranes, presupuestos. */
    @Transactional(readOnly = true)
    public java.util.Set<UUID> origins(UUID id) {
        CommercialDocument document = requireDocument(id);
        java.util.Set<UUID> found = new java.util.LinkedHashSet<>();
        java.util.Collection<UUID> level = List.of(id);
        while (!level.isEmpty()) {
            level = repository.findIdsConvertedTo(document.getCompanyId(), level).stream().filter(found::add).toList();
        }
        return found;
    }

    @Transactional
    public DocumentResponse changeBillingReference(UUID id, String reference) {
        CommercialDocument document = requireDocument(id);
        if (document.getStatus() != DocumentStatus.DRAFT && document.getStatus() != DocumentStatus.CONFIRMED) {
            throw new BusinessRuleException("La referencia solo se puede cambiar antes de facturar el documento.");
        }
        document.assignBillingReference(reference);
        return DocumentResponse.from(repository.save(document));
    }

    @Transactional
    public DocumentResponse updatePaymentStatus(UUID id, PaymentStatus status) {
        CommercialDocument document = requireDocument(id);
        if (!document.getType().isInvoice()) {
            throw new BusinessRuleException("El estado de cobro solo se aplica a facturas.");
        }
        if (status == PaymentStatus.NOT_APPLICABLE) {
            throw new BusinessRuleException("Una factura debe tener un estado de cobro aplicable.");
        }
        document.updatePaymentStatus(status);
        events.record("CommercialDocument", document.getId(), "InvoicePaymentStatusChanged",
                Map.of("documentId", document.getId(), "status", status, "companyId", document.getCompanyId()));
        return DocumentResponse.from(document);
    }

    @Transactional
    public DocumentResponse updateFiscal(UUID id, InvoiceFiscalRequest request) {
        var document = requireDocument(id);
        if (!document.getType().isInvoice() || document.getStatus()!=DocumentStatus.DRAFT)
            throw new BusinessRuleException("Solo puedes cambiar los datos fiscales de una factura en borrador.");
        applyFiscalClassification(document, request.invoiceKind(), request.rectificationType(), request.rectifiedDocumentId());
        var type = request.customerTaxIdentificationType()==null ? TaxIdentificationType.NIF : request.customerTaxIdentificationType();
        String tax = request.customerTaxId()==null ? "" : request.customerTaxId().trim().toUpperCase(java.util.Locale.ROOT);
        String country = type==TaxIdentificationType.NIF ? "ES" : request.customerTaxCountry();
        if (!tax.isEmpty() && country==null)
            throw new BusinessRuleException("Indica el país del identificador.");
        document.applyCustomerTaxSnapshot(tax.isEmpty()?null:tax,type,country);
        return DocumentResponse.from(repository.save(document));
    }

    private void applyFiscalClassification(CommercialDocument document, InvoiceKind requested,
                                            RectificationType method, UUID originalId) {
        var kind = requested==null ? document.getInvoiceKind() : requested;
        if (document.getType()==DocumentType.INVOICE) {
            if (kind==null || kind.isRectifying() || method!=null || originalId!=null)
                throw new BusinessRuleException("Selecciona una clasificación de factura ordinaria sin rectificación.");
            document.classify(kind,null,null,null,null);
            return;
        }
        if (kind==null || !kind.isRectifying() || method==null || originalId==null)
            throw new BusinessRuleException("Indica el motivo R1 a R5, el método y la factura original.");
        var original=repository.findByIdAndCompanyId(originalId,document.getCompanyId())
                .orElseThrow(()->new BusinessRuleException("La factura original no existe en la empresa activa."));
        if (!original.isIssued() || original.getType()!=DocumentType.INVOICE)
            throw new BusinessRuleException("Selecciona una factura ordinaria expedida. No se admiten borradores.");
        if (!document.getCustomerId().equals(original.getCustomerId()) || !document.getCurrency().equals(original.getCurrency())
                || original.getIssueDate().isAfter(document.getIssueDate()))
            throw new BusinessRuleException("Comprueba cliente, moneda y fecha de la factura original.");
        if ((kind==InvoiceKind.R5)!=(original.getInvoiceKind()==InvoiceKind.F2))
            throw new BusinessRuleException("Usa R5 solo para rectificar una simplificada y R1 a R4 para completas.");
        if (method==RectificationType.SUBSTITUTION && document.getLines().stream().anyMatch(l->l.getUnitPrice().signum()<0))
            throw new BusinessRuleException("Para una reducción con importe negativo utiliza diferencias.");
        document.classify(kind,method,originalId,original.getDocumentNumber(),original.getIssueDate());
    }

    /**
     * Cambia el comercial de un documento. No es dato
     * fiscal, así que se admite también en facturas expedidas. Sin comercial, el documento queda sin él.
     */
    @Transactional
    public DocumentResponse changeSalesperson(UUID id, UUID salespersonId) {
        CommercialDocument document = requireDocument(id);
        if (salespersonId == null) {
            document.assignSalesperson(null, null);
        } else {
            var salesperson = masterDataService.findSalesperson(salespersonId);
            if (!salesperson.active() && !salespersonId.equals(document.getSalespersonId())) {
                throw new BusinessRuleException("El comercial " + salesperson.name() + " está dado de baja.");
            }
            document.assignSalesperson(salesperson.id(), salesperson.name());
        }
        return DocumentResponse.from(repository.save(document));
    }

    private CommercialDocument requireDocument(UUID id) {
        return repository.findByIdAndCompanyId(id, companyProvider.requireCompanyId())
                .orElseThrow(() -> new ResourceNotFoundException("Documento", id));
    }
    /**
     * Número del documento nuevo. Una serie que pide número lo toma de la petición sin
     * tocar el contador; las demás, del contador. Pedir un número en una serie que no lo pide es un error.
     */
    private String numberFor(UUID companyId, NumberingScheme series, CreateDocumentRequest request) {
        String manual = request.documentNumber() == null ? "" : request.documentNumber().trim();
        if (series.options().asksNumber()) {
            if (manual.isEmpty()) throw new BusinessRuleException("La serie " + series.getName() + " pide el número del documento.");
            return requireFreeNumber(companyId, request.type(), manual);
        }
        if (!manual.isEmpty()) throw new BusinessRuleException("La serie " + series.getName() + " no admite número a mano.");
        return numberGenerator.next(companyId, series, request.issueDate());
    }

    private String requireFreeNumber(UUID companyId, DocumentType type, String number) {
        if (repository.existsByCompanyIdAndTypeAndDocumentNumber(companyId, type, number)) {
            throw new BusinessRuleException("Ya hay un documento de este tipo con el número " + number + ".");
        }
        return number;
    }

    /**
     * La serie del documento, aunque se haya desactivado después: sigue mandando en sus documentos. Los antiguos,
     * sin serie, se comportan como la predeterminada de su tipo.
     */
    private NumberingScheme seriesOf(CommercialDocument document) {
        if (document.getNumberingSchemeId() != null) {
            var own = numberingSchemes.findByIdAndCompanyId(document.getNumberingSchemeId(), document.getCompanyId());
            if (own.isPresent()) return own.get();
        }
        return numberGenerator.resolveScheme(document.getCompanyId(), document.getType(), null);
    }

    /** «Pasará al documento…» de la serie de origen, si es del tipo al que se convierte y está activa. */
    private NumberingScheme targetSeries(UUID companyId, SeriesOptions sourceSeries, DocumentType targetType) {
        if (sourceSeries.nextSchemeId() != null) {
            var next = numberingSchemes.findByIdAndCompanyId(sourceSeries.nextSchemeId(), companyId)
                    .filter(scheme -> scheme.isActive() && scheme.getDocumentType() == targetType);
            if (next.isPresent()) return next.get();
        }
        return numberGenerator.resolveScheme(companyId, targetType, null);
    }

    private DocumentLine toLine(ResolvedDocumentLine line) {
        DocumentLine documentLine = new DocumentLine(line.productId(), line.productCode(), line.description(),
                line.requestedQuantity(), line.billedQuantity(), line.displayUnitPrice(), line.discountPercentage(),
                line.taxPercentage(), line.tariffId(), line.tariffCode(), line.pricingResolvedAmount(),
                line.pricingTraceJson(), line.taxCodeId(), line.taxCode(), line.taxCountryCode(), line.taxName(),
                line.taxExempt());
        documentLine.applyFiscalQualification(line.taxQualification(), line.taxExemptionCause(),
                line.taxRegimeKey());
        return documentLine;
    }
}
