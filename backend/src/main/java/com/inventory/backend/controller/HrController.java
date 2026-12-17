package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.HrDTO;
import com.inventory.backend.service.HrService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/hr")
@RequiredArgsConstructor
public class HrController {
    private final HrService hrService;

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('STAFF_VIEW') or hasAuthority('USER_READ') or hasAuthority('PAYROLL_SUMMARY_VIEW')")
    public ResponseEntity<ApiResponse<HrDTO.Summary>> summary() {
        return ResponseEntity.ok(ApiResponse.ok("HR summary retrieved", hrService.summary()));
    }

    @GetMapping("/attendance")
    @PreAuthorize("hasAuthority('STAFF_VIEW') or hasAuthority('USER_READ') or hasAuthority('PAYROLL_DETAIL_VIEW')")
    public ResponseEntity<ApiResponse<java.util.List<HrDTO.Attendance>>> attendance(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.ok("Attendance retrieved", hrService.attendance(from, to)));
    }

    @PostMapping("/attendance")
    @PreAuthorize("hasAuthority('STAFF_CREATE') or hasAuthority('STAFF_UPDATE') or hasAuthority('USER_UPDATE')")
    public ResponseEntity<ApiResponse<HrDTO.Attendance>> saveAttendance(
            @Valid @RequestBody HrDTO.AttendanceRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Attendance saved", hrService.saveAttendance(request)));
    }

    @GetMapping("/leave")
    @PreAuthorize("hasAuthority('STAFF_VIEW') or hasAuthority('USER_READ') or hasAuthority('PAYROLL_DETAIL_VIEW')")
    public ResponseEntity<ApiResponse<java.util.List<HrDTO.Leave>>> leaves() {
        return ResponseEntity.ok(ApiResponse.ok("Leave requests retrieved", hrService.leaves()));
    }

    @PostMapping("/leave")
    @PreAuthorize("hasAuthority('STAFF_CREATE') or hasAuthority('STAFF_UPDATE') or hasAuthority('USER_UPDATE')")
    public ResponseEntity<ApiResponse<HrDTO.Leave>> createLeave(@Valid @RequestBody HrDTO.LeaveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Leave request submitted", hrService.createLeave(request)));
    }

    @PostMapping("/leave/{id}/approve")
    @PreAuthorize("hasAuthority('STAFF_UPDATE') or hasAuthority('USER_UPDATE')")
    public ResponseEntity<ApiResponse<HrDTO.Leave>> approveLeave(
            @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok("Leave request approved",
                hrService.reviewLeave(id, true, body == null ? null : body.get("note"))));
    }

    @PostMapping("/leave/{id}/reject")
    @PreAuthorize("hasAuthority('STAFF_UPDATE') or hasAuthority('USER_UPDATE')")
    public ResponseEntity<ApiResponse<HrDTO.Leave>> rejectLeave(
            @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok("Leave request rejected",
                hrService.reviewLeave(id, false, body == null ? null : body.get("note"))));
    }

    @GetMapping("/contracts")
    @PreAuthorize("hasAuthority('STAFF_VIEW') or hasAuthority('USER_READ') or hasAuthority('PAYROLL_DETAIL_VIEW')")
    public ResponseEntity<ApiResponse<java.util.List<HrDTO.Contract>>> contracts() {
        return ResponseEntity.ok(ApiResponse.ok("Employment contracts retrieved", hrService.contracts()));
    }

    @PostMapping("/contracts")
    @PreAuthorize("hasAuthority('STAFF_UPDATE') or hasAuthority('PAYROLL_PROCESS')")
    public ResponseEntity<ApiResponse<HrDTO.Contract>> createContract(
            @Valid @RequestBody HrDTO.ContractRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Employment contract recorded", hrService.createContract(request)));
    }

    @PostMapping("/contracts/{id}/terminate")
    @PreAuthorize("hasAuthority('STAFF_UPDATE') or hasAuthority('PAYROLL_PROCESS')")
    public ResponseEntity<ApiResponse<HrDTO.Contract>> terminateContract(
            @PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok("Employment contract terminated",
                hrService.terminateContract(id, body == null ? null : body.get("note"))));
    }
}
