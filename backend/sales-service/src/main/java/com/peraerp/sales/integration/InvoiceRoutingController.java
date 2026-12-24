package com.peraerp.sales.integration;

import com.peraerp.sales.config.CurrentCompanyProvider;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class InvoiceRoutingController {
    private final CurrentCompanyProvider company;
    private final InvoiceRouting routing;
    private final FiscalQueue queue;

    InvoiceRoutingController(CurrentCompanyProvider company,InvoiceRouting routing,FiscalQueue queue) {
        this.company=company; this.routing=routing; this.queue=queue;
    }

    @GetMapping("/connections/issuance")
    public InvoiceRouting.Options options() { return routing.options(company.requireCompanyId(),false,true); }

    @GetMapping("/documents/issuance-options")
    public InvoiceRouting.Options choices() { return routing.options(company.requireCompanyId(),false,false); }

    @PutMapping("/connections/issuance")
    public InvoiceRouting.Options save(@RequestBody InvoiceRouting.Policy policy) {
        return routing.save(company.requireCompanyId(),policy);
    }

    @PostMapping("/connections/issuance/banks")
    public InvoiceRouting.Options bank(@RequestBody InvoiceRouting.Bank bank) {
        return routing.bank(company.requireCompanyId(),bank);
    }

    @DeleteMapping("/connections/issuance/banks/{id}")
    public InvoiceRouting.Options remove(@PathVariable UUID id) { return routing.remove(company.requireCompanyId(),id); }

    @GetMapping("/documents/{id}/fiscal-route")
    public Map<String,Object> status(@PathVariable UUID id) { return queue.info(company.requireCompanyId(),id); }

    @PostMapping("/documents/{id}/fiscal-route")
    public Map<String,Object> send(@PathVariable UUID id) {
        UUID tenant=company.requireCompanyId();
        queue.dispatch(tenant,id,false);
        return queue.info(tenant,id);
    }

    public record Resolution(@jakarta.validation.constraints.NotNull FiscalQueue.Outcome outcome,
                             @jakarta.validation.constraints.Size(max=60) String remoteId) {}

    @PostMapping("/documents/{id}/fiscal-route/resolution")
    public Map<String,Object> resolve(@PathVariable UUID id,@jakarta.validation.Valid @RequestBody Resolution request,
                                      java.security.Principal principal) {
        UUID tenant=company.requireCompanyId();
        String actor=principal instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken token
                ? token.getToken().getClaimAsString("username") : null;
        queue.resolve(tenant,id,request.outcome(),request.remoteId(),actor);
        return queue.info(tenant,id);
    }
}
