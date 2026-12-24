package com.peraerp.sales.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BillingCalendarRepository extends JpaRepository<BillingCalendar, UUID> {
    Optional<BillingCalendar> findByIdAndCompanyId(UUID id, UUID companyId);

    List<BillingCalendar> findAllByCompanyIdOrderByName(UUID companyId);
}
