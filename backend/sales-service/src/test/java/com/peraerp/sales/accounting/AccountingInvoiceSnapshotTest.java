package com.peraerp.sales.accounting;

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

class AccountingInvoiceSnapshotTest {
    @Test
    void aSubstitutionIsPostedByItsDifferenceBecauseTheOriginalIsAlreadyInTheBooks() {
        CommercialDocument original = document(DocumentType.INVOICE, "100", null);
        CommercialDocument corrected = document(DocumentType.RECTIFYING_INVOICE, "80", RectificationType.SUBSTITUTION);

        AccountingInvoiceSnapshot snapshot = AccountingInvoiceSnapshot.from(corrected, original);

        assertThat(snapshot.baseNetAmount()).isEqualByComparingTo("-20");
        assertThat(snapshot.baseTaxAmount()).isEqualByComparingTo("-4.20");
        assertThat(snapshot.baseTotalAmount()).isEqualByComparingTo("-24.20");
    }

    @Test
    void aCreditNoteByDifferencesKeepsItsSignAndAnOldOneIsSubtracted() {
        assertThat(AccountingInvoiceSnapshot.from(document(DocumentType.RECTIFYING_INVOICE, "-100",
                RectificationType.DIFFERENCES), null).baseTotalAmount()).isEqualByComparingTo("-121");
        assertThat(AccountingInvoiceSnapshot.from(document(DocumentType.RECTIFYING_INVOICE, "100", null), null)
                .baseTotalAmount()).isEqualByComparingTo("-121");
    }

    private CommercialDocument document(DocumentType type, String price, RectificationType rectification) {
        CommercialDocument document = new CommercialDocument(UUID.randomUUID(), "DOC-1", type, UUID.randomUUID(),
                "C1", "Cliente", LocalDate.now(), null, "EUR", null, null, null);
        document.addLine(new DocumentLine(null, null, "Servicio", BigDecimal.ONE, new BigDecimal(price),
                BigDecimal.ZERO, new BigDecimal("21")));
        document.recalculate(new DocumentAmountsCalculator());
        document.applyCurrencySnapshot("EUR", BigDecimal.ONE, document.getIssueDate(), "TEST");
        if (rectification != null) {
            document.classify(InvoiceKind.R4, rectification, UUID.randomUUID(), "FAC-1", LocalDate.now());
        }
        return document;
    }
}
