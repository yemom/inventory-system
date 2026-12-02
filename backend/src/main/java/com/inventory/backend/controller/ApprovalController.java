package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.model.ApprovalPolicy;
import com.inventory.backend.service.ApprovalService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/approvals")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;

    @GetMapping("/pending")
    @PreAuthorize("hasAnyAuthority('SALE_VOID_APPROVE','SALE_REFUND_APPROVE','STOCK_ADJUSTMENT_APPROVE','EXPENSE_APPROVE','RETURN_APPROVE','PURCHASE_APPROVE','AUDIT_LOG_VIEW')")
    public ResponseEntity<ApiResponse<Page<Map<String, Object>>>> pending(
            @RequestParam(required = false) String entityType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok("Pending approval queue",
                approvalService.pending(entityType, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100))))));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyAuthority('SALE_VOID_APPROVE','SALE_REFUND_APPROVE','STOCK_ADJUSTMENT_APPROVE','EXPENSE_APPROVE','RETURN_APPROVE','PURCHASE_APPROVE','AUDIT_LOG_VIEW')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> history(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Approval history", approvalService.history(id)));
    }

    @PostMapping("/{id}/delegate")
    @PreAuthorize("hasAnyAuthority('SALE_VOID_APPROVE','SALE_REFUND_APPROVE','STOCK_ADJUSTMENT_APPROVE','EXPENSE_APPROVE','RETURN_APPROVE','PURCHASE_APPROVE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delegate(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        Long targetUserId = body != null && body.get("targetUserId") != null
                ? Long.valueOf(String.valueOf(body.get("targetUserId"))) : null;
        if (targetUserId == null) {
            throw new IllegalArgumentException("targetUserId is required.");
        }
        String note = body.get("note") == null ? null : String.valueOf(body.get("note"));
        return ResponseEntity.ok(ApiResponse.ok("Approval request delegated",
                approvalService.delegate(id, targetUserId, note)));
    }

    @PostMapping("/{id}/escalate")
    @PreAuthorize("hasAnyAuthority('SALE_VOID_APPROVE','SALE_REFUND_APPROVE','STOCK_ADJUSTMENT_APPROVE','EXPENSE_APPROVE','RETURN_APPROVE','PURCHASE_APPROVE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalate(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? null : body.get("reason");
        return ResponseEntity.ok(ApiResponse.ok("Approval request escalated",
                approvalService.escalate(id, reason)));
    }

    @GetMapping("/policies")
    @PreAuthorize("hasAuthority('SETTINGS_VIEW')")
    public ResponseEntity<ApiResponse<List<ApprovalPolicy>>> policies() {
        return ResponseEntity.ok(ApiResponse.ok("Approval policies", approvalService.listPolicies()));
    }

    @PutMapping("/policies/{entityType}")
    @PreAuthorize("hasAuthority('SYSTEM_SETTINGS_MANAGE')")
    public ResponseEntity<ApiResponse<ApprovalPolicy>> upsertPolicy(
            @PathVariable String entityType,
            @RequestBody Map<String, Object> body) {
        String permission = body.get("requiredPermission") == null ? null : String.valueOf(body.get("requiredPermission"));
        BigDecimal threshold = body.get("thresholdAmount") == null ? null : new BigDecimal(String.valueOf(body.get("thresholdAmount")));
        Integer levels = body.get("requiredLevels") == null ? null : Integer.valueOf(String.valueOf(body.get("requiredLevels")));
        Boolean makerChecker = body.get("makerCheckerEnforced") == null ? null : Boolean.valueOf(String.valueOf(body.get("makerCheckerEnforced")));
        Boolean active = body.get("active") == null ? null : Boolean.valueOf(String.valueOf(body.get("active")));
        return ResponseEntity.ok(ApiResponse.ok("Approval policy saved",
                approvalService.upsertPolicy(entityType, permission, threshold, levels, makerChecker, active)));
    }
}
