package com.inventory.backend.repository;

import com.inventory.backend.model.AccountingOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AccountingOutboxEventRepository extends JpaRepository<AccountingOutboxEvent, Long> {
    List<AccountingOutboxEvent> findByStatusOrderByCreatedAtAsc(String status);
    boolean existsBySourceTypeAndSourceIdAndEventType(String sourceType, String sourceId, String eventType);
}
