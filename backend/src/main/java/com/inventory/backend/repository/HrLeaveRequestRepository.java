package com.inventory.backend.repository;

import com.inventory.backend.model.HrLeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HrLeaveRequestRepository extends JpaRepository<HrLeaveRequest, Long> {
    List<HrLeaveRequest> findAllByOrderByCreatedAtDesc();
    List<HrLeaveRequest> findByBranch_IdOrderByCreatedAtDesc(String branchId);
}
