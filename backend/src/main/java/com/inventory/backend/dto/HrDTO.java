package com.inventory.backend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class HrDTO {
    private HrDTO() {}

    public record Attendance(
            Long id, Long employeeUserId, String employeeId, String employeeName,
            String department, String branchId, LocalDate workDate,
            LocalTime checkIn, LocalTime checkOut, String status, String notes) {}

    public record Leave(
            Long id, Long employeeUserId, String employeeId, String employeeName,
            String department, String branchId, String leaveType, LocalDate startDate,
            LocalDate endDate, String reason, String status, String reviewNote,
            LocalDateTime createdAt, String reviewedBy) {}

    public record Contract(
            Long id, Long employeeUserId, String employeeId, String employeeName,
            String department, String branchId, String contractNumber, String contractType,
            LocalDate startDate, LocalDate endDate, String status, String notes) {}

    public record AttendanceRequest(
            Long employeeUserId, LocalDate workDate, LocalTime checkIn, LocalTime checkOut,
            String status, String notes) {}

    public record LeaveRequest(
            Long employeeUserId, String leaveType, LocalDate startDate,
            LocalDate endDate, String reason) {}

    public record ContractRequest(
            Long employeeUserId, String contractType, LocalDate startDate,
            LocalDate endDate, String notes) {}

    public record Summary(long employees, long attendanceToday, long pendingLeave,
                          long activeContracts) {}
}
