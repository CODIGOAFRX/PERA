package com.peraerp.finance.receivable;

import com.peraerp.finance.receivable.CollectionDtos.*;
import com.peraerp.finance.receivable.ReceiptDtos.ReceiptOperationResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Cobros vistos desde el documento: lo que ha pagado el cliente, lo que falta y cuándo vence. */
@RestController
@RequestMapping("/api/v1/receipts")
public class DocumentCollectionController {
    private final DocumentCollectionService service;
    private final ReceiptService receipts;

    public DocumentCollectionController(DocumentCollectionService service, ReceiptService receipts) {
        this.service = service;
        this.receipts = receipts;
    }

    @GetMapping("/documents/{documentId}")
    CollectionResponse find(@PathVariable UUID documentId) { return service.find(documentId); }

    @PostMapping("/documents/{documentId}/prepare")
    CollectionResponse prepare(@PathVariable UUID documentId) { return service.prepare(documentId); }

    @PostMapping("/documents/{documentId}/payments")
    CollectionResponse pay(@PathVariable UUID documentId, @Valid @RequestBody PaymentRequest request) { return service.pay(documentId, request); }

    @PutMapping("/documents/{documentId}/schedule")
    CollectionResponse reschedule(@PathVariable UUID documentId, @Valid @RequestBody ScheduleRequest request) { return service.reschedule(documentId, request); }

    @PostMapping("/advances/{advanceId}/refund")
    AdvanceResponse refund(@PathVariable UUID advanceId, @Valid @RequestBody RefundRequest request) { return service.refund(advanceId, request); }

    @PostMapping("/collect")
    ReceiptOperationResponse collect(@Valid @RequestBody ReceiptsPaymentRequest request) { return receipts.collectSeveral(request.receiptIds(), request.payment()); }
}
