package com.inventory.backend.service;

import com.inventory.backend.dto.HrDTO;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.CustomUserDetails;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class HrService {
    private final HrAttendanceRepository attendanceRepository;
    private final HrLeaveRequestRepository leaveRepository;
    private final HrEmploymentContractRepository contractRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public HrDTO.Summary summary() {
        List<User> employees = userRepository.findAll().stream()
                .filter(user -> !Boolean.TRUE.equals(user.getIsDeleted()))
                .filter(this::inSelectedBranch)
                .toList();
        List<HrDTO.Attendance> today = attendance(LocalDate.now(), LocalDate.now());
        long pendingLeave = leaves().stream().filter(item -> "PENDING".equals(item.status())).count();
        long activeContracts = contracts().stream().filter(item -> "ACTIVE".equals(item.status())).count();
        return new HrDTO.Summary(employees.size(),
                today.stream().filter(item -> "PRESENT".equals(item.status())).count(),
                pendingLeave, activeContracts);
    }

    @Transactional(readOnly = true)
    public List<HrDTO.Attendance> attendance(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("The attendance end date cannot be before its start date.");
        }
        String branchId = BranchContext.getCurrentBranchId();
        List<HrAttendanceRecord> rows = branchId == null
                ? attendanceRepository.findByWorkDateBetweenOrderByWorkDateDesc(start, end)
                : attendanceRepository.findByBranch_IdAndWorkDateBetweenOrderByWorkDateDesc(branchId, start, end);
        return rows.stream().map(this::attendanceDto).toList();
    }

    public HrDTO.Attendance saveAttendance(HrDTO.AttendanceRequest request) {
        if (request == null || request.employeeUserId() == null || request.workDate() == null) {
            throw new IllegalArgumentException("An employee and work date are required.");
        }
        if (request.workDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Attendance cannot be recorded for a future date.");
        }
        String status = request.status() == null || request.status().isBlank()
                ? "PRESENT" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!List.of("PRESENT", "ABSENT", "REMOTE", "HOLIDAY").contains(status)) {
            throw new IllegalArgumentException("Attendance status must be PRESENT, ABSENT, REMOTE, or HOLIDAY.");
        }
        if (request.checkIn() != null && request.checkOut() != null
                && request.checkOut().isBefore(request.checkIn())) {
            throw new IllegalArgumentException("Check-out time cannot be before check-in time.");
        }

        User employee = requireEmployee(request.employeeUserId());
        Branch branch = selectedBranch();
        HrAttendanceRecord record = attendanceRepository
                .findByEmployee_IdAndWorkDate(employee.getId(), request.workDate())
                .orElseGet(HrAttendanceRecord::new);
        if (record.getId() != null && !sameBranch(record.getBranch(), branch)) {
            throw new IllegalArgumentException("Attendance for this employee and date is already recorded in another branch.");
        }
        record.setEmployee(employee);
        record.setBranch(branch);
        record.setWorkDate(request.workDate());
        record.setCheckIn(request.checkIn());
        record.setCheckOut(request.checkOut());
        record.setStatus(status);
        record.setNotes(blankToNull(request.notes()));
        record.setCreatedBy(currentUser());
        HrAttendanceRecord saved = attendanceRepository.save(record);
        audit("HR_ATTENDANCE_SAVED", "HR_ATTENDANCE", saved.getId(), employee.getEmployeeId());
        return attendanceDto(saved);
    }

    @Transactional(readOnly = true)
    public List<HrDTO.Leave> leaves() {
        String branchId = BranchContext.getCurrentBranchId();
        List<HrLeaveRequest> rows = branchId == null
                ? leaveRepository.findAllByOrderByCreatedAtDesc()
                : leaveRepository.findByBranch_IdOrderByCreatedAtDesc(branchId);
        return rows.stream().map(this::leaveDto).toList();
    }

    public HrDTO.Leave createLeave(HrDTO.LeaveRequest request) {
        if (request == null || request.employeeUserId() == null
                || request.startDate() == null || request.endDate() == null
                || request.leaveType() == null || request.leaveType().isBlank()) {
            throw new IllegalArgumentException("Employee, leave type, start date, and end date are required.");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Leave end date cannot be before its start date.");
        }
        User employee = requireEmployee(request.employeeUserId());
        HrLeaveRequest leave = new HrLeaveRequest();
        leave.setEmployee(employee);
        leave.setBranch(selectedBranch());
        leave.setLeaveType(request.leaveType().trim().toUpperCase(Locale.ROOT));
        leave.setStartDate(request.startDate());
        leave.setEndDate(request.endDate());
        leave.setReason(blankToNull(request.reason()));
        HrLeaveRequest saved = leaveRepository.save(leave);
        audit("HR_LEAVE_REQUESTED", "HR_LEAVE", saved.getId(), employee.getEmployeeId());
        return leaveDto(saved);
    }

    public HrDTO.Leave reviewLeave(Long id, boolean approve, String note) {
        HrLeaveRequest leave = leaveRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Leave request not found: id=" + id));
        requireSelectedBranch(leave.getBranch());
        if (!"PENDING".equals(leave.getStatus())) {
            throw new IllegalArgumentException("Only a pending leave request can be reviewed.");
        }
        leave.setStatus(approve ? "APPROVED" : "REJECTED");
        leave.setReviewedBy(currentUser());
        leave.setReviewedAt(LocalDateTime.now());
        leave.setReviewNote(blankToNull(note));
        HrLeaveRequest saved = leaveRepository.save(leave);
        audit(approve ? "HR_LEAVE_APPROVED" : "HR_LEAVE_REJECTED", "HR_LEAVE",
                saved.getId(), saved.getReviewNote());
        return leaveDto(saved);
    }

    @Transactional(readOnly = true)
    public List<HrDTO.Contract> contracts() {
        String branchId = BranchContext.getCurrentBranchId();
        List<HrEmploymentContract> rows = branchId == null
                ? contractRepository.findAllByOrderByCreatedAtDesc()
                : contractRepository.findByBranch_IdOrderByCreatedAtDesc(branchId);
        return rows.stream().map(this::contractDto).toList();
    }

    public HrDTO.Contract createContract(HrDTO.ContractRequest request) {
        if (request == null || request.employeeUserId() == null
                || request.contractType() == null || request.contractType().isBlank()
                || request.startDate() == null) {
            throw new IllegalArgumentException("Employee, contract type, and start date are required.");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Contract end date cannot be before its start date.");
        }
        User employee = requireEmployee(request.employeeUserId());
        HrEmploymentContract contract = new HrEmploymentContract();
        contract.setEmployee(employee);
        contract.setBranch(selectedBranch());
        contract.setContractNumber("HR-" + UUID.randomUUID());
        contract.setContractType(request.contractType().trim().toUpperCase(Locale.ROOT));
        contract.setStartDate(request.startDate());
        contract.setEndDate(request.endDate());
        contract.setNotes(blankToNull(request.notes()));
        contract.setCreatedBy(currentUser());
        HrEmploymentContract saved = contractRepository.save(contract);
        audit("HR_CONTRACT_CREATED", "HR_CONTRACT", saved.getId(), employee.getEmployeeId());
        return contractDto(saved);
    }

    public HrDTO.Contract terminateContract(Long id, String note) {
        HrEmploymentContract contract = contractRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Employment contract not found: id=" + id));
        requireSelectedBranch(contract.getBranch());
        if (!"ACTIVE".equals(contract.getStatus())) {
            throw new IllegalArgumentException("Only an active employment contract can be terminated.");
        }
        contract.setStatus("TERMINATED");
        String terminationNote = blankToNull(note);
        if (terminationNote != null) {
            contract.setNotes(contract.getNotes() == null
                    ? terminationNote : contract.getNotes() + "\n" + terminationNote);
        }
        HrEmploymentContract saved = contractRepository.save(contract);
        audit("HR_CONTRACT_TERMINATED", "HR_CONTRACT", saved.getId(), terminationNote);
        return contractDto(saved);
    }

    private User requireEmployee(Long id) {
        User employee = userRepository.findById(id)
                .filter(user -> !Boolean.TRUE.equals(user.getIsDeleted()))
                .orElseThrow(() -> new IllegalArgumentException("Active employee not found: id=" + id));
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null && employee.getBranchEntity() != null
                && !branchId.equals(employee.getBranchEntity().getId())) {
            throw new IllegalArgumentException("Employee is not assigned to the selected branch.");
        }
        return employee;
    }

    private Branch selectedBranch() {
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId == null) return null;
        return branchRepository.findById(branchId)
                .orElseThrow(() -> new IllegalArgumentException("Selected branch was not found."));
    }

    private void requireSelectedBranch(Branch recordBranch) {
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null && (recordBranch == null || !branchId.equals(recordBranch.getId()))) {
            throw new IllegalArgumentException("Record is not available in the selected branch.");
        }
    }

    private boolean inSelectedBranch(User user) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null || user.getBranchEntity() == null
                || branchId.equals(user.getBranchEntity().getId());
    }

    private static boolean sameBranch(Branch left, Branch right) {
        return left == null ? right == null : right != null && left.getId().equals(right.getId());
    }

    private HrDTO.Attendance attendanceDto(HrAttendanceRecord record) {
        User employee = record.getEmployee();
        return new HrDTO.Attendance(record.getId(), employee.getId(), employee.getEmployeeId(),
                employee.getFullName(), employee.getDepartment(),
                record.getBranch() == null ? null : record.getBranch().getId(),
                record.getWorkDate(), record.getCheckIn(), record.getCheckOut(),
                record.getStatus(), record.getNotes());
    }

    private HrDTO.Leave leaveDto(HrLeaveRequest leave) {
        User employee = leave.getEmployee();
        return new HrDTO.Leave(leave.getId(), employee.getId(), employee.getEmployeeId(),
                employee.getFullName(), employee.getDepartment(),
                leave.getBranch() == null ? null : leave.getBranch().getId(),
                leave.getLeaveType(), leave.getStartDate(), leave.getEndDate(),
                leave.getReason(), leave.getStatus(), leave.getReviewNote(),
                leave.getCreatedAt(), leave.getReviewedBy() == null
                        ? null : leave.getReviewedBy().getFullName());
    }

    private HrDTO.Contract contractDto(HrEmploymentContract contract) {
        User employee = contract.getEmployee();
        return new HrDTO.Contract(contract.getId(), employee.getId(), employee.getEmployeeId(),
                employee.getFullName(), employee.getDepartment(),
                contract.getBranch() == null ? null : contract.getBranch().getId(),
                contract.getContractNumber(), contract.getContractType(), contract.getStartDate(),
                contract.getEndDate(), contract.getStatus(), contract.getNotes());
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails details)) {
            return null;
        }
        return details.getUser();
    }

    private void audit(String action, String entity, Long id, String detail) {
        User actor = currentUser();
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                action, entity, String.valueOf(id), detail);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
