package com.inventory.backend.repository;

import com.inventory.backend.model.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BranchRepository extends JpaRepository<Branch, String> {
    Optional<Branch> findByIdAndTenantId(String id, String tenantId);
    List<Branch> findByTenantIdOrderByNameAscCodeAsc(String tenantId);
}
