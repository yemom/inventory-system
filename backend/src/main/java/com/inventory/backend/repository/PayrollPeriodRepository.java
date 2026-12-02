package com.inventory.backend.repository;

import com.inventory.backend.model.PayrollPeriod;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {
    boolean existsByYearAndMonth(int year, int month);
    Optional<PayrollPeriod> findByYearAndMonth(int year, int month);
    List<PayrollPeriod> findAllByOrderByYearDescMonthDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PayrollPeriod p WHERE p.id = :id")
    Optional<PayrollPeriod> findByIdForUpdate(@Param("id") Long id);

    /**
     * Atomically reserves one tenant/year/month payroll period. PostgreSQL's
     * composite unique constraint arbitrates concurrent application instances;
     * the loser can read and return the winner without poisoning its transaction.
     */
    @Modifying
    @Query(value = """
            INSERT INTO payroll_periods (tenant_id, period_year, period_month, status, rule_version)
            VALUES (:tenantId, :year, :month, 'DRAFT', :ruleVersion)
            ON CONFLICT (tenant_id, period_year, period_month) DO NOTHING
            """, nativeQuery = true)
    int insertDraftIfAbsent(
            @Param("tenantId") String tenantId,
            @Param("year") int year,
            @Param("month") int month,
            @Param("ruleVersion") String ruleVersion);
}
