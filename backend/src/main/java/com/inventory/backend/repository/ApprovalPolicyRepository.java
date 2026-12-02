package com.inventory.backend.repository;

import com.inventory.backend.model.ApprovalPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApprovalPolicyRepository extends JpaRepository<ApprovalPolicy, Long> {
    Optional<ApprovalPolicy> findByEntityTypeIgnoreCase(String entityType);
}
