package com.peraerp.finance.receivable;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAdvanceRepository extends JpaRepository<CustomerAdvance, UUID> {
    List<CustomerAdvance> findAllByCompanyIdAndDocumentIdInOrderByCollectionDateAscReceiptNumberAsc(UUID companyId, Collection<UUID> documentIds);
    Optional<CustomerAdvance> findByIdAndCompanyId(UUID id, UUID companyId);
}
