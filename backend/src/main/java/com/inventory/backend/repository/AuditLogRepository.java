package com.inventory.backend.repository;

import com.inventory.backend.model.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByUserIdOrderByTimestampDesc(Long userId);
    List<AuditLog> findTop100ByOrderByTimestampDesc();

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (CAST(:branchId AS string) IS NULL OR a.branchId = CAST(:branchId AS string))
              AND (CAST(:action AS string) IS NULL OR UPPER(a.action) = UPPER(CAST(:action AS string)))
              AND (CAST(:entityType AS string) IS NULL OR UPPER(a.entityType) = UPPER(CAST(:entityType AS string)))
              AND (:userId IS NULL OR a.userId = :userId)
              AND (CAST(:from AS java.time.LocalDateTime) IS NULL OR a.timestamp >= :from)
              AND (CAST(:to AS java.time.LocalDateTime) IS NULL OR a.timestamp <= :to)
            ORDER BY a.timestamp DESC, a.id DESC
            """)
    Page<AuditLog> search(
            @Param("branchId") String branchId,
            @Param("action") String action,
            @Param("entityType") String entityType,
            @Param("userId") Long userId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable);
}
