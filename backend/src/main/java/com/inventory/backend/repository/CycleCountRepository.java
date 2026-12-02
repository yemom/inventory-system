package com.inventory.backend.repository;

import com.inventory.backend.model.CycleCount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CycleCountRepository extends JpaRepository<CycleCount, Long> {
    List<CycleCount> findAllByOrderByCreatedAtDescIdDesc();
}
