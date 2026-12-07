package com.inventory.backend.repository;

import com.inventory.backend.model.CrmQuotation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrmQuotationRepository extends JpaRepository<CrmQuotation, Long> {
    List<CrmQuotation> findAllByOrderByCreatedAtDesc();
    List<CrmQuotation> findByBranch_IdOrderByCreatedAtDesc(String branchId);
}
