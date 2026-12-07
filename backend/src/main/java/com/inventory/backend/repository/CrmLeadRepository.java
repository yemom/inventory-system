package com.inventory.backend.repository;

import com.inventory.backend.model.CrmLead;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrmLeadRepository extends JpaRepository<CrmLead, Long> {
    List<CrmLead> findAllByOrderByCreatedAtDesc();
    List<CrmLead> findByBranch_IdOrderByCreatedAtDesc(String branchId);
}
