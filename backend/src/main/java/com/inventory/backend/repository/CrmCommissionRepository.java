package com.inventory.backend.repository;

import com.inventory.backend.model.CrmCommission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CrmCommissionRepository extends JpaRepository<CrmCommission, Long> {
    List<CrmCommission> findAllByOrderByCreatedAtDesc();
    List<CrmCommission> findByBranch_IdOrderByCreatedAtDesc(String branchId);
    boolean existsBySaleOrder_Id(Long saleOrderId);
}
