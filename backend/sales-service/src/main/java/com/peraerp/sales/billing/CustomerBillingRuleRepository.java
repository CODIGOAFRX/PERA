package com.peraerp.sales.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerBillingRuleRepository extends JpaRepository<CustomerBillingRule, UUID> {
    Optional<CustomerBillingRule> findByCompanyIdAndCustomerId(UUID companyId, UUID customerId);

    List<CustomerBillingRule> findAllByCompanyId(UUID companyId);
}
