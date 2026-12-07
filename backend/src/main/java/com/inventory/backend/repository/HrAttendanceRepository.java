package com.inventory.backend.repository;

import com.inventory.backend.model.HrAttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HrAttendanceRepository extends JpaRepository<HrAttendanceRecord, Long> {
    List<HrAttendanceRecord> findByWorkDateBetweenOrderByWorkDateDesc(LocalDate from, LocalDate to);
    List<HrAttendanceRecord> findByBranch_IdAndWorkDateBetweenOrderByWorkDateDesc(
            String branchId, LocalDate from, LocalDate to);
    Optional<HrAttendanceRecord> findByEmployee_IdAndWorkDate(Long employeeId, LocalDate workDate);
}
