package com.inventory.backend.repository;

import com.inventory.backend.model.HrEmploymentContract;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HrEmploymentContractRepository extends JpaRepository<HrEmploymentContract, Long> {
    List<HrEmploymentContract> findAllByOrderByCreatedAtDesc();
    List<HrEmploymentContract> findByBranch_IdOrderByCreatedAtDesc(String branchId);
}
