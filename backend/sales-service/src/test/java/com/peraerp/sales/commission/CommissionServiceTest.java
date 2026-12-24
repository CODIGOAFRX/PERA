package com.peraerp.sales.commission;

import com.peraerp.sales.document.CommercialDocument;
import com.peraerp.sales.document.DocumentAmountsCalculator;
import com.peraerp.sales.document.DocumentLine;
import com.peraerp.sales.document.DocumentType;
import com.peraerp.sales.verifactu.domain.InvoiceKind;
import com.peraerp.sales.verifactu.domain.RectificationType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CommissionServiceTest {
    private final CommercialDocument original = document("FAC-1", DocumentType.INVOICE, "100", null);

    @Test
    void aNegativeCreditNoteCancelsTheSale() {
        CommercialDocument credit = document("REC-1", DocumentType.RECTIFYING_INVOICE, "-100", RectificationType.DIFFERENCES);

        assertThat(base(original, null).add(base(credit, null))).isEqualByComparingTo("0");
    }

    @Test
    void anUpwardDifferenceAddsToTheSale() {
        CommercialDocument increase = document("REC-2", DocumentType.RECTIFYING_INVOICE, "30", RectificationType.DIFFERENCES);

        assertThat(base(increase, null)).isEqualByComparingTo("30");
    }

    @Test
    void aSubstitutionOnlyCountsTheChangeSoTheSaleIsNotPaidTwice() {
        CommercialDocument corrected = document("REC-3", DocumentType.RECTIFYING_INVOICE, "80", RectificationType.SUBSTITUTION);

        assertThat(base(original, null).add(base(corrected, original))).isEqualByComparingTo("80");
        assertThat(CommissionService.baseLines(corrected, original)).extracting(CommissionService.BaseLine::order)
                .doesNotHaveDuplicates();
    }

    @Test
    void creditNotesFromBeforeTheFiscalClassificationStillSubtract() {
        CommercialDocument old = document("REC-4", DocumentType.RECTIFYING_INVOICE, "100", null);

        assertThat(base(old, null)).isEqualByComparingTo("-100");
    }

    private static BigDecimal base(CommercialDocument document, CommercialDocument replaced) {
        return CommissionService.baseLines(document, replaced).stream().map(CommissionService.BaseLine::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private CommercialDocument document(String number, DocumentType type, String price, RectificationType rectification) {
        CommercialDocument document = new CommercialDocument(UUID.randomUUID(), number, type, UUID.randomUUID(),
                "C1", "Cliente", LocalDate.now(), null, "EUR", null, null, null);
        document.addLine(new DocumentLine(null, null, "Servicio", BigDecimal.ONE, new BigDecimal(price),
                BigDecimal.ZERO, new BigDecimal("21")));
        document.recalculate(new DocumentAmountsCalculator());
        if (rectification != null) {
            document.classify(InvoiceKind.R4, rectification, UUID.randomUUID(), "FAC-1", LocalDate.now());
        }
        return document;
    }
}
