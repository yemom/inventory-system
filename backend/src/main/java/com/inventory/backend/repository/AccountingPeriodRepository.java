package com.inventory.backend.repository;

import com.inventory.backend.model.AccountingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountingPeriodRepository extends JpaRepository<AccountingPeriod, Long> {
    Optional<AccountingPeriod> findByPeriodCode(String periodCode);
    List<AccountingPeriod> findAllByOrderByPeriodCodeDesc();
    List<AccountingPeriod> findByStatusOrderByPeriodCodeDesc(String status);
}
