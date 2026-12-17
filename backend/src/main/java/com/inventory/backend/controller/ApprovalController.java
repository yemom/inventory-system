package com.inventory.backend.controller;

import com.inventory.backend.dto.ApiResponse;
import com.inventory.backend.dto.DelegateApprovalRequest;
import com.inventory.backend.dto.EscalateApprovalRequest;
import com.inventory.backend.dto.UpsertApprovalPolicyRequest;
import com.inventory.backend.model.ApprovalPolicy;
import com.inventory.backend.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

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
            @Valid @RequestBody DelegateApprovalRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("Approval request delegated",
                approvalService.delegate(id, body.getTargetUserId(), body.getNote())));
    }

    @PostMapping("/{id}/escalate")
    @PreAuthorize("hasAnyAuthority('SALE_VOID_APPROVE','SALE_REFUND_APPROVE','STOCK_ADJUSTMENT_APPROVE','EXPENSE_APPROVE','RETURN_APPROVE','PURCHASE_APPROVE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> escalate(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) EscalateApprovalRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("Approval request escalated",
                approvalService.escalate(id, body == null ? null : body.getReason())));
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
            @Valid @RequestBody UpsertApprovalPolicyRequest body) {
        return ResponseEntity.ok(ApiResponse.ok("Approval policy saved",
                approvalService.upsertPolicy(entityType, body.getRequiredPermission(), body.getThresholdAmount(),
                        body.getRequiredLevels(), body.getMakerCheckerEnforced(), body.getActive())));
    }
}
