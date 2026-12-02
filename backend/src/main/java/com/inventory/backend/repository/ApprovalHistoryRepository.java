package com.inventory.backend.repository;

import com.inventory.backend.model.ApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalHistoryRepository extends JpaRepository<ApprovalHistory, Long> {
    List<ApprovalHistory> findByApprovalRequestIdOrderByCreatedAtAsc(Long approvalRequestId);
}
