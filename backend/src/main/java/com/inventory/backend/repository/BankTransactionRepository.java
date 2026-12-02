package com.inventory.backend.repository;

import com.inventory.backend.model.BankTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long> {
    List<BankTransaction> findByBankAccountIdOrderByTransactionDateDescIdDesc(Long bankAccountId);
    List<BankTransaction> findByBankAccountIdAndReconciledFalseOrderByTransactionDateAscIdAsc(Long bankAccountId);
}
