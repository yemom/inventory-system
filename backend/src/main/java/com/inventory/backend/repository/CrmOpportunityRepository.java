package com.inventory.backend.repository;

import com.inventory.backend.model.CrmOpportunity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrmOpportunityRepository extends JpaRepository<CrmOpportunity, Long> {
    List<CrmOpportunity> findAllByOrderByCreatedAtDesc();
    List<CrmOpportunity> findByBranch_IdOrderByCreatedAtDesc(String branchId);
    java.util.Optional<CrmOpportunity> findFirstByLead_IdOrderByCreatedAtDesc(Long leadId);
}
