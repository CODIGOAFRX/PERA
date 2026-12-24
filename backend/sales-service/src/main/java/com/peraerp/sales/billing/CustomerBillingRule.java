package com.peraerp.sales.billing;

import com.peraerp.platform.domain.CompanyScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

/** Cuándo se factura a un cliente y cómo se agrupan sus albaranes. */
@Entity
@Table(name = "customer_billing_rules")
public class CustomerBillingRule extends CompanyScopedEntity {
    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;
    @Column(name = "calendar_id")
    private UUID calendarId;
    @Enumerated(EnumType.STRING) @Column(name = "grouping_mode", nullable = false, length = 20)
    private BillingGrouping grouping = BillingGrouping.DOCUMENT;

    protected CustomerBillingRule() {}

    public CustomerBillingRule(UUID companyId, UUID customerId) {
        super(companyId);
        this.customerId = customerId;
    }

    public void update(UUID calendarId, BillingGrouping grouping) {
        this.calendarId = calendarId;
        this.grouping = grouping;
    }

    public UUID getCustomerId() { return customerId; }
    public UUID getCalendarId() { return calendarId; }
    public BillingGrouping getGrouping() { return grouping; }
}
