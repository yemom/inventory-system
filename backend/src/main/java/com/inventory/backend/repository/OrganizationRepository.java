package com.inventory.backend.repository;

import com.inventory.backend.model.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationRepository extends JpaRepository<Organization, String> {
    boolean existsBySlug(String slug);
}
