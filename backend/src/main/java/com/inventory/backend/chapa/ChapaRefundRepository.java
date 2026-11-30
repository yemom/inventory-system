package com.inventory.backend.chapa;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface ChapaRefundRepository extends JpaRepository<ChapaRefund, Long> {

    Optional<ChapaRefund> findByIdempotencyKey(String idempotencyKey);

    Optional<ChapaRefund> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);

    Optional<ChapaRefund> findByChapaRefundId(String chapaRefundId);

    List<ChapaRefund> findByChapaTransactionId(Long chapaTransactionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ChapaRefund r WHERE r.id = :id")
    Optional<ChapaRefund> findByIdForUpdate(@Param("id") Long id);

    /** Total already successfully refunded for an original payment. */
    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM ChapaRefund r "
            + "WHERE r.paymentId = :paymentId AND r.status = com.inventory.backend.chapa.ChapaRefund$Status.COMPLETED")
    BigDecimal sumCompletedForPayment(@Param("paymentId") Long paymentId);
}
