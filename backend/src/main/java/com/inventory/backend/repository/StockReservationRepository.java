package com.inventory.backend.repository;

import com.inventory.backend.model.StockReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {
    List<StockReservation> findAllByOrderByCreatedAtDescIdDesc();
    List<StockReservation> findByProductIdAndWarehouseIdAndStatus(Long productId, Long warehouseId, String status);
}
