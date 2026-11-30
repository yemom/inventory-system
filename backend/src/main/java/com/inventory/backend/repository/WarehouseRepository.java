package com.inventory.backend.repository;

import com.inventory.backend.model.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    boolean existsByName(String name);
    List<Warehouse> findByActiveTrue();
    List<Warehouse> findByActiveTrueOrderByIdAsc();

    /** Exact-name lookup used to resolve the cashier's branch to its selling warehouse. */
    java.util.Optional<Warehouse> findByNameIgnoreCaseAndActiveTrue(String name);
}
