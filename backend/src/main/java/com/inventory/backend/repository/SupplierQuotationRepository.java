package com.inventory.backend.repository;

import com.inventory.backend.model.SupplierQuotation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupplierQuotationRepository extends JpaRepository<SupplierQuotation, Long> {
    List<SupplierQuotation> findByRfqIdOrderByTotalAmountAsc(Long rfqId);
}
