package com.inventory.backend.repository;

import com.inventory.backend.model.ApprovalRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, Long> {

    Optional<ApprovalRequest> findByEntityTypeAndEntityId(String entityType, String entityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ApprovalRequest a WHERE a.id = :id")
    Optional<ApprovalRequest> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT a FROM ApprovalRequest a
            WHERE a.status IN ('PENDING', 'ESCALATED')
              AND (CAST(:branchId AS string) IS NULL OR a.branch.id = CAST(:branchId AS string))
              AND (CAST(:entityType AS string) IS NULL OR a.entityType = CAST(:entityType AS string))
            ORDER BY a.requestedAt ASC
            """)
    Page<ApprovalRequest> findPendingInBranch(
            @Param("branchId") String branchId,
            @Param("entityType") String entityType,
            Pageable pageable);
}
