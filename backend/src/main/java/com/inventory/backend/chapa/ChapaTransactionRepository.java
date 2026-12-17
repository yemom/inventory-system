package com.inventory.backend.chapa;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChapaTransactionRepository extends JpaRepository<ChapaTransaction, Long> {

    /** Transactions are looked up only by locally stored server-generated reference. */
    Optional<ChapaTransaction> findByTxRef(String txRef);

    /** Uniqueness is enforced by the database; this is the fast pre-check. */
    boolean existsByTxRef(String txRef);

    Optional<ChapaTransaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * Row-level pessimistic lock for concurrent verification / webhook +
     * return processing of the same transaction. Combined with the atomic
     * PENDING -&gt; COMPLETED transition, a completed transaction can never be
     * credited twice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ChapaTransaction c WHERE c.txRef = :txRef")
    Optional<ChapaTransaction> findByTxRefForUpdate(@Param("txRef") String txRef);

    List<ChapaTransaction> findBySaleOrderIdAndStatus(Long saleOrderId, ChapaTransaction.Status status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ChapaTransaction c WHERE c.saleOrderId = :saleOrderId ORDER BY c.id ASC")
    List<ChapaTransaction> findBySaleOrderIdForUpdate(@Param("saleOrderId") Long saleOrderId);

    @Query("""
            SELECT c FROM ChapaTransaction c
            WHERE c.tenantId = :tenantId
              AND c.status = com.inventory.backend.chapa.ChapaTransaction$Status.PENDING
              AND c.initializationAmbiguous = false
              AND c.reservationExpiresAt IS NOT NULL
              AND c.reservationExpiresAt < :now
            ORDER BY c.id ASC
            """)
    List<ChapaTransaction> findExpiredPendingForTenant(
            @Param("tenantId") String tenantId,
            @Param("now") java.time.LocalDateTime now);

    /**
     * Total reserved by pending (not yet settled) Chapa checkouts on a sale.
     * Expired reservations are NOT counted; ambiguous pending still counts.
     */
    @Query("SELECT COALESCE(SUM(c.amount), 0) FROM ChapaTransaction c " +
            "WHERE c.saleOrderId = :saleOrderId AND c.status = com.inventory.backend.chapa.ChapaTransaction$Status.PENDING AND (c.reservationExpiresAt IS NULL OR c.reservationExpiresAt > :now)")
    java.math.BigDecimal sumPendingForSale(@Param("saleOrderId") Long saleOrderId, @Param("now") java.time.LocalDateTime now);

    /** Scoped idempotency lookup: tenant + sale + key + ACTIVE pending. */
    Optional<ChapaTransaction> findByTenantIdAndSaleOrderIdAndIdempotencyKeyAndStatus(
            String tenantId, Long saleOrderId, String idempotencyKey, ChapaTransaction.Status status);

    /** Any tenant+sale+key match (for match/reject checks regardless of status). */
    List<ChapaTransaction> findByTenantIdAndSaleOrderIdAndIdempotencyKey(
            String tenantId, Long saleOrderId, String idempotencyKey);

    /** Any tenant+key match (key reuse with a different sale is rejected). */
    List<ChapaTransaction> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);

    /**
     * Looks up the tenant_id for a tx_ref without Hibernate tenant filtering.
     * Used by the public webhook endpoint before the tenant context is established.
     * {@code tx_ref} is globally unique, so this is safe.
     */
    @Query(value = "SELECT tenant_id FROM chapa_transactions WHERE tx_ref = :txRef", nativeQuery = true)
    Optional<String> findTenantIdByTxRef(@Param("txRef") String txRef);
}
