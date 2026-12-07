package com.inventory.backend.repository;

import com.inventory.backend.model.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    boolean existsByName(String name);
    List<Warehouse> findByActiveTrue();
    List<Warehouse> findByActiveTrueOrderByIdAsc();

    /** Exact-name lookup used to resolve the cashier's branch to its selling warehouse. */
    java.util.Optional<Warehouse> findByNameIgnoreCaseAndActiveTrue(String name);

    List<Warehouse> findAllByBranch_Id(String branchId);
    List<Warehouse> findAllByIsDeletedFalseOrderByIdAsc();
    List<Warehouse> findAllByBranch_IdAndIsDeletedFalseOrderByIdAsc(String branchId);
    List<Warehouse> findByBranch_IdAndActiveTrueAndSellingEnabledTrueAndIsDeletedFalseOrderByIdAsc(String branchId);
    List<Warehouse> findByBranch_IdAndActiveTrueOrderByIdAsc(String branchId);
    Optional<Warehouse> findByIdAndBranch_Id(Long id, String branchId);
    Optional<Warehouse> findByNameIgnoreCaseAndActiveTrueAndBranch_Id(String name, String branchId);
}
