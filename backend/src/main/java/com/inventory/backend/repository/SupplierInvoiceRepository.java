package com.inventory.backend.repository;

import com.inventory.backend.model.SupplierInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupplierInvoiceRepository extends JpaRepository<SupplierInvoice, Long> {
    List<SupplierInvoice> findAllByOrderByCreatedAtDescIdDesc();
    List<SupplierInvoice> findByPurchaseOrderId(Long purchaseOrderId);
}
