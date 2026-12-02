package com.inventory.backend.repository;

import com.inventory.backend.model.BankReconciliation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BankReconciliationRepository extends JpaRepository<BankReconciliation, Long> {
    List<BankReconciliation> findByBankAccountIdOrderByStatementDateDescIdDesc(Long bankAccountId);
    List<BankReconciliation> findAllByOrderByStatementDateDescIdDesc();
}
