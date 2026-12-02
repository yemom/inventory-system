package com.inventory.backend.repository;

import com.inventory.backend.model.StockLot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StockLotRepository extends JpaRepository<StockLot, Long> {
    List<StockLot> findAllByOrderByExpiryDateAscIdDesc();
    List<StockLot> findByExpiryDateBeforeAndStatus(LocalDate date, String status);
    Optional<StockLot> findByProductIdAndWarehouseIdAndLotNumber(Long productId, Long warehouseId, String lotNumber);
}
