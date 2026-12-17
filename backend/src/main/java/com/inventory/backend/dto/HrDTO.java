package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
            @NotNull(message = "An employee is required.")
            Long employeeUserId,
            @NotNull(message = "A work date is required.")
            LocalDate workDate,
            LocalTime checkIn, LocalTime checkOut,
            @Size(max = 20, message = "Status must not exceed 20 characters.")
            String status,
            @Size(max = 500, message = "Notes must not exceed 500 characters.")
            String notes) {}

    public record LeaveRequest(
            @NotNull(message = "An employee is required.")
            Long employeeUserId,
            @NotBlank(message = "A leave type is required.")
            @Size(max = 40, message = "Leave type must not exceed 40 characters.")
            String leaveType,
            @NotNull(message = "A start date is required.")
            LocalDate startDate,
            @NotNull(message = "An end date is required.")
            LocalDate endDate,
            @Size(max = 500, message = "Reason must not exceed 500 characters.")
            String reason) {}

    public record ContractRequest(
            @NotNull(message = "An employee is required.")
            Long employeeUserId,
            @NotBlank(message = "A contract type is required.")
            @Size(max = 40, message = "Contract type must not exceed 40 characters.")
            String contractType,
            @NotNull(message = "A start date is required.")
            LocalDate startDate,
            LocalDate endDate,
            @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
            String notes) {}

    public record Summary(long employees, long attendanceToday, long pendingLeave,
                          long activeContracts) {}
}
