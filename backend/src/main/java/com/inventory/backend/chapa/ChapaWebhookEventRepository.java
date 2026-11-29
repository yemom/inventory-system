package com.inventory.backend.chapa;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChapaWebhookEventRepository extends JpaRepository<ChapaWebhookEvent, Long> {

    boolean existsByEventKey(String eventKey);
}
