package com.inventory.backend.repository;

import com.inventory.backend.model.ManufacturingBom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ManufacturingBomRepository extends JpaRepository<ManufacturingBom, Long> {
    List<ManufacturingBom> findAllByOrderByCreatedAtDesc();
    List<ManufacturingBom> findByBranch_IdOrderByCreatedAtDesc(String branchId);
    List<ManufacturingBom> findByProduct_IdOrderByVersionDesc(Long productId);
}
