package com.peraerp.sales.billing;

import com.peraerp.sales.billing.BillingDtos.*;
import com.peraerp.sales.document.DocumentResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
public class BillingController {
    private final BillingService service;

    public BillingController(BillingService service) { this.service = service; }

    @GetMapping("/calendars") List<CalendarResponse> calendars() { return service.calendars(); }

    @PostMapping("/calendars") @ResponseStatus(HttpStatus.CREATED)
    CalendarResponse create(@Valid @RequestBody CalendarRequest request) { return service.saveCalendar(null, request); }

    @PutMapping("/calendars/{id}")
    CalendarResponse update(@PathVariable UUID id, @Valid @RequestBody CalendarRequest request) { return service.saveCalendar(id, request); }

    @GetMapping("/customer-rules") List<RuleResponse> rules() { return service.rules(); }

    @PutMapping("/customer-rules/{customerId}")
    RuleResponse rule(@PathVariable UUID customerId, @Valid @RequestBody RuleRequest request) { return service.saveRule(customerId, request); }

    @GetMapping("/pending") List<Pending> pending() { return service.pending(); }

    @PostMapping("/preview") List<Group> preview(@Valid @RequestBody PreviewRequest request) { return service.preview(request); }

    @PostMapping("/invoices") @ResponseStatus(HttpStatus.CREATED)
    DocumentResponse issue(@Valid @RequestBody IssueRequest request) { return service.issue(request); }
}
