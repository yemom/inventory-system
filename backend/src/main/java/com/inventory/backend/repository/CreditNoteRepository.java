package com.inventory.backend.repository;

import com.inventory.backend.model.CreditNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CreditNoteRepository extends JpaRepository<CreditNote, Long> {
    Optional<CreditNote> findByCreditNoteNumber(String creditNoteNumber);
    List<CreditNote> findAllByOrderByCreatedAtDescIdDesc();
    List<CreditNote> findByCustomerIdOrderByCreatedAtDescIdDesc(Long customerId);
    List<CreditNote> findBySupplierIdOrderByCreatedAtDescIdDesc(Long supplierId);
}
