package com.peraerp.sales.billing;

import com.peraerp.sales.config.CurrentCompanyProvider;
import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.document.CommercialDocumentRepository;
import com.peraerp.sales.document.DocumentService;
import com.peraerp.sales.document.DocumentType;
import com.peraerp.sales.integration.InvoiceRouting;
import com.peraerp.sales.masterdata.CustomerSnapshot;
import com.peraerp.sales.masterdata.SalesMasterDataService;
import com.peraerp.sales.numbering.NumberingResetPeriod;
import com.peraerp.sales.numbering.NumberingScheme;
import com.peraerp.sales.verifactu.domain.TaxIdentificationType;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BillingTest {
    private final UUID company = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private final NumberingScheme series = new NumberingScheme(company, "FAC", "Facturas", DocumentType.INVOICE,
            "F", "{seq}", NumberingResetPeriod.YEARLY, 1, true, true);

    @Test
    void elDia31FacturaTambienEnLosMesesCortos() {
        BillingCalendar calendar = calendar(Set.of(), Set.of(15, 31));
        assertThat(calendar.lastBillingDay(LocalDate.of(2027, 3, 1))).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(calendar.lastBillingDay(LocalDate.of(2027, 2, 27))).isEqualTo(LocalDate.of(2027, 2, 15));
        assertThat(calendar.lastBillingDay(LocalDate.of(2027, 1, 30))).isEqualTo(LocalDate.of(2027, 1, 15));
    }

    @Test
    void unViernesSigueTocandoElLunesAunqueNadieEntraraElFinDeSemana() {
        assertThat(calendar(Set.of(5), Set.of()).lastBillingDay(LocalDate.of(2026, 12, 20))).isEqualTo(LocalDate.of(2026, 12, 18));
    }

    @Test
    void agrupaPorClientePorReferenciaOPorAlbaran() {
        List<CommercialDocument> notes = List.of(note(1, "Obra Norte"), note(2, "obra norte"), note(3, "Tienda Sur"), note(4, null));
        assertThat(sizes(notes, BillingGrouping.CUSTOMER)).containsExactly(4);
        assertThat(sizes(notes, BillingGrouping.REFERENCE)).containsExactly(2, 1, 1);
        assertThat(sizes(notes, BillingGrouping.DOCUMENT)).containsExactly(1, 1, 1, 1);
    }

    @Test
    void separaLoQueNoPuedeIrEnLaMismaFactura() {
        CommercialDocument other = new CommercialDocument(company, "ALB-9", DocumentType.DELIVERY_NOTE, customer, "C1", "Cliente",
                LocalDate.of(2026, 12, 5), null, "EUR", null, UUID.randomUUID(), null);
        ReflectionTestUtils.setField(other, "id", UUID.randomUUID());
        CommercialDocument seller = note(6, null);
        seller.assignSalesperson(UUID.randomUUID(), "Marta");
        CommercialDocument november = note(7, null);
        ReflectionTestUtils.setField(november, "issueDate", LocalDate.of(2026, 11, 30));
        CommercialDocument dollars = note(8, null);
        dollars.applyCurrencySnapshot("USD", new BigDecimal("1.1"), LocalDate.of(2026, 12, 8), "BCE");
        assertThat(sizes(List.of(note(1, null), other, seller, november, dollars), BillingGrouping.CUSTOMER)).containsExactly(1, 1, 1, 1, 1);
    }

    @Test
    void unAlbaranSinNifVaConLosDemasDelCliente() {
        CommercialDocument first = note(2, null);
        first.applyCustomerTaxSnapshot("B12345674", TaxIdentificationType.NIF, "ES");
        CommercialDocument changed = note(3, null);
        changed.applyCustomerTaxSnapshot("A58818501", TaxIdentificationType.NIF, "ES");
        assertThat(sizes(List.of(note(1, null), first), BillingGrouping.CUSTOMER)).containsExactly(2);
        assertThat(sizes(List.of(first, changed), BillingGrouping.CUSTOMER)).containsExactly(1, 1);
    }

    @Test
    void soloAvisaDelNifSiTampocoEstaEnLaFichaYAvisaDeLaSerie() {
        var repository = mock(CommercialDocumentRepository.class);
        var documents = mock(DocumentService.class);
        var current = mock(CurrentCompanyProvider.class);
        var masterData = mock(SalesMasterDataService.class);
        var routing = mock(InvoiceRouting.class);
        var customerData = mock(CustomerSnapshot.class);
        var service = new BillingService(mock(BillingCalendarRepository.class), mock(CustomerBillingRuleRepository.class),
                repository, documents, current, masterData, routing);
        LocalDate today = LocalDate.now();
        CommercialDocument note = note(1, null);
        ReflectionTestUtils.setField(note, "issueDate", today);
        ReflectionTestUtils.setField(series, "id", UUID.randomUUID());
        when(current.requireCompanyId()).thenReturn(company);
        when(repository.findBillable(company, today)).thenReturn(List.of(note));
        when(documents.invoiceSeriesOf(note)).thenReturn(series);
        when(masterData.requireActiveCustomer(customer)).thenReturn(customerData);
        var request = new BillingDtos.PreviewRequest(Set.of(), true, null, null, today);

        assertThat(service.preview(request).getFirst().warnings()).contains(BillingDtos.Warning.MISSING_TAX_ID);
        when(customerData.taxId()).thenReturn("12345678Z");
        assertThat(service.preview(request).getFirst().warnings()).containsExactly(BillingDtos.Warning.ZERO_TOTAL);
        when(routing.rejectsFullInvoice(company, series.getId(), today)).thenReturn(true);
        assertThat(service.preview(request).getFirst().warnings()).contains(BillingDtos.Warning.SIMPLIFIED_SERIES);
    }

    private List<Integer> sizes(List<CommercialDocument> notes, BillingGrouping grouping) {
        return BillingGroups.of(notes, note -> series, note -> grouping).stream().map(List::size).toList();
    }

    private BillingCalendar calendar(Set<Integer> week, Set<Integer> month) {
        BillingCalendar calendar = new BillingCalendar(company);
        calendar.update("Prueba", week, month, true);
        return calendar;
    }

    private CommercialDocument note(int day, String reference) {
        CommercialDocument note = new CommercialDocument(company, "ALB-" + day, DocumentType.DELIVERY_NOTE, customer, "C1", "Cliente",
                LocalDate.of(2026, 12, day), null, "EUR", null, null, null);
        ReflectionTestUtils.setField(note, "id", UUID.randomUUID());
        note.assignBillingReference(reference);
        return note;
    }
}
