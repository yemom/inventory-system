package com.inventory.backend.repository;

import com.inventory.backend.model.StockReservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {

    List<StockReservation> findAllByOrderByCreatedAtDescIdDesc();

    List<StockReservation> findByProductIdAndWarehouseIdAndStatus(Long productId, Long warehouseId, String status);

    List<StockReservation> findBySaleOrderIdOrderByIdAsc(Long saleOrderId);

    List<StockReservation> findBySaleOrderIdAndStatusOrderByIdAsc(Long saleOrderId, String status);

    boolean existsBySaleOrderIdAndStatus(Long saleOrderId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sr FROM StockReservation sr WHERE sr.saleOrder.id = :saleOrderId ORDER BY sr.id ASC")
    List<StockReservation> findBySaleOrderIdForUpdate(@Param("saleOrderId") Long saleOrderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sr FROM StockReservation sr WHERE sr.saleOrder.id = :saleOrderId AND sr.status = :status ORDER BY sr.id ASC")
    List<StockReservation> findBySaleOrderIdAndStatusForUpdate(
            @Param("saleOrderId") Long saleOrderId,
            @Param("status") String status);

    @Query("""
            SELECT COALESCE(SUM(sr.quantity), 0)
            FROM StockReservation sr
            WHERE sr.product.id = :productId
              AND sr.warehouse.id = :warehouseId
              AND sr.status = 'ACTIVE'
            """)
    int sumActiveQuantity(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

    @Query("""
            SELECT COALESCE(SUM(sr.quantity), 0)
            FROM StockReservation sr
            WHERE sr.product.id = :productId
              AND sr.status = 'ACTIVE'
            """)
    int sumActiveQuantityForProduct(@Param("productId") Long productId);

    @Query("""
            SELECT sr.product.id, COALESCE(SUM(sr.quantity), 0)
            FROM StockReservation sr
            WHERE sr.warehouse.id = :warehouseId
              AND sr.status = 'ACTIVE'
            GROUP BY sr.product.id
            """)
    List<Object[]> sumActiveByWarehouse(@Param("warehouseId") Long warehouseId);

    @Query("""
            SELECT sr.product.id, COALESCE(SUM(sr.quantity), 0)
            FROM StockReservation sr
            WHERE sr.status = 'ACTIVE'
            GROUP BY sr.product.id
            """)
    List<Object[]> sumActiveGroupedByProduct();

    @Query("""
            SELECT DISTINCT sr.saleOrder.id
            FROM StockReservation sr
            WHERE sr.status = 'ACTIVE'
              AND sr.expiresAt IS NOT NULL
              AND sr.expiresAt < :now
              AND sr.saleOrder IS NOT NULL
            ORDER BY sr.saleOrder.id ASC
            """)
    List<Long> findExpiredActiveSaleOrderIds(@Param("now") LocalDateTime now);

    @Query("""
            SELECT sr FROM StockReservation sr
            WHERE sr.status = 'ACTIVE'
              AND sr.expiresAt IS NOT NULL
              AND sr.expiresAt < :now
              AND sr.saleOrder IS NULL
            ORDER BY sr.id ASC
            """)
    List<StockReservation> findExpiredOrphanActiveReservations(@Param("now") LocalDateTime now);
}
