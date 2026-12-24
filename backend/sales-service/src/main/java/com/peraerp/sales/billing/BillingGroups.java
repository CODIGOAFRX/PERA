package com.peraerp.sales.billing;

import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.numbering.NumberingScheme;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;

/** Reparte albaranes en facturas. Lo que no puede ir junto en una factura se separa siempre, se agrupe como se agrupe. */
final class BillingGroups {
    private BillingGroups() {}

    /**
     * Cliente, NIF, moneda y cambio, forma de pago, comercial y serie de destino son únicos en una factura. El mes,
     * porque una factura recapitulativa solo admite operaciones del mismo mes natural (art. 13 del RD 1619/2012).
     */
    private record Key(UUID customerId, String taxId, String currency, BigDecimal rate, LocalDate rateDate,
                       UUID paymentMethodId, UUID salespersonId, UUID seriesId, YearMonth month, LocalDate sameDate,
                       String split) {}

    static List<List<CommercialDocument>> of(List<CommercialDocument> notes,
                                             Function<CommercialDocument, NumberingScheme> series,
                                             Function<CommercialDocument, BillingGrouping> grouping) {
        Map<UUID, TreeSet<String>> taxIds = new LinkedHashMap<>();
        for (CommercialDocument note : notes) {
            if (!taxId(note).isEmpty()) taxIds.computeIfAbsent(note.getCustomerId(), id -> new TreeSet<>()).add(taxId(note));
        }
        Map<Key, List<CommercialDocument>> groups = new LinkedHashMap<>();
        for (CommercialDocument note : notes) {
            groups.computeIfAbsent(key(note, series.apply(note), grouping.apply(note),
                    taxIds.getOrDefault(note.getCustomerId(), new TreeSet<>())), key -> new ArrayList<>()).add(note);
        }
        return List.copyOf(groups.values());
    }

    private static Key key(CommercialDocument note, NumberingScheme series, BillingGrouping grouping, Collection<String> taxIds) {
        // Un albarán de antes de tener el NIF va con los demás del cliente, no en otra factura.
        String taxId = taxId(note).isEmpty() && taxIds.size() == 1 ? taxIds.iterator().next() : taxId(note);
        boolean foreign = !note.getCurrency().equals(note.getBaseCurrency());
        // Si la factura hereda el número del albarán, no puede salir de varios.
        String split = grouping == BillingGrouping.DOCUMENT || series.options().sameNumberAsSource() ? note.getId().toString()
                : grouping == BillingGrouping.REFERENCE ? reference(note) : "";
        return new Key(note.getCustomerId(), taxId, note.getCurrency(),
                foreign ? note.getExchangeRate().stripTrailingZeros() : null, foreign ? note.getExchangeRateDate() : null,
                note.getPaymentMethodId(), note.getSalespersonId(), series.getId(), YearMonth.from(note.getIssueDate()),
                series.options().sameDateAsSource() ? note.getIssueDate() : null, split);
    }

    private static String taxId(CommercialDocument note) {
        return note.getCustomerTaxIdSnapshot() == null ? "" : note.getCustomerTaxIdSnapshot().trim().toUpperCase(Locale.ROOT);
    }

    private static String reference(CommercialDocument note) {
        return note.getBillingReference() == null ? "" : note.getBillingReference().toUpperCase(Locale.ROOT);
    }
}
