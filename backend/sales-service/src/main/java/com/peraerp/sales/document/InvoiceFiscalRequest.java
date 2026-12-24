package com.peraerp.sales.document;

import com.peraerp.sales.verifactu.domain.*;
import jakarta.validation.constraints.*;
import java.util.UUID;

public record InvoiceFiscalRequest(@NotNull InvoiceKind invoiceKind, RectificationType rectificationType,
        UUID rectifiedDocumentId, @Size(max=30) String customerTaxId, TaxIdentificationType customerTaxIdentificationType,
        @Pattern(regexp="[A-Z]{2}") String customerTaxCountry) {}
