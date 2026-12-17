package com.inventory.backend.service;

import com.inventory.backend.filter.RequestIdFilter;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.RolePermissionCatalog;
import com.inventory.backend.tenant.BranchContext;
import com.inventory.backend.tenant.TenantContext;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalPolicyRepository policyRepository;
    private final ApprovalRequestRepository requestRepository;
    private final ApprovalHistoryRepository historyRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public boolean isStrictMakerCheckerEnabled() {
        return organizationRepository.findById(TenantContext.getCurrentTenantId())
                .map(Organization::isStrictMakerChecker)
                .orElse(false);
    }

    /**
     * Enforces separation of duties: a maker (creator/requester) cannot approve
     * their own submission. Non-SUPER_ADMIN actors are always blocked from
     * self-approval; SUPER_ADMIN is also blocked when organization strict
     * maker-checker mode is enabled.
     */
    @Transactional(readOnly = true)
    public void enforceMakerChecker(User requester, User approver, String entityType) {
        if (requester == null || approver == null || requester.getId() == null || approver.getId() == null) {
            return;
        }
        if (!requester.getId().equals(approver.getId())) {
            return;
        }
        ApprovalPolicy policy = policyRepository.findByEntityTypeIgnoreCase(entityType).orElse(null);
        if (policy != null && !policy.isMakerCheckerEnforced()) {
            return;
        }
        boolean isSuperAdmin = approver.getRole() != null
                && RolePermissionCatalog.SUPER_ADMIN.equals(approver.getRole().getName());
        boolean strictOrg = organizationRepository.findById(TenantContext.getCurrentTenantId())
                .map(Organization::isStrictMakerChecker)
                .orElse(false);
        if (!isSuperAdmin || strictOrg) {
            throw new AccessDeniedException(
                    "Maker-checker violation: the creator or requester cannot approve their own " + entityType + ".");
        }
    }

    @Transactional
    public ApprovalRequest recordSubmission(String entityType, String entityId, String reference,
                                            BigDecimal amount, Branch branch, User requester, String notes) {
        Optional<ApprovalRequest> existing = requestRepository.findByEntityTypeAndEntityId(entityType, entityId);
        if (existing.isPresent()) {
            return existing.get();
        }
        ApprovalPolicy policy = policyRepository.findByEntityTypeIgnoreCase(entityType).orElse(null);
        int levels = policy != null && policy.getRequiredLevels() != null ? Math.max(1, policy.getRequiredLevels()) : 1;
        if (branch == null && BranchContext.getCurrentBranchId() != null) {
            branch = branchRepository.findByIdAndTenantId(
                    BranchContext.getCurrentBranchId(), TenantContext.getCurrentTenantId()).orElse(null);
        }
        ApprovalRequest req = requestRepository.save(ApprovalRequest.builder()
                .branch(branch)
                .entityType(entityType)
                .entityId(entityId)
                .reference(reference)
                .amount(amount)
                .status(ApprovalRequest.STATUS_PENDING)
                .currentLevel(1)
                .requiredLevels(levels)
                .requestedBy(requester)
                .requestedByUsername(requester != null ? requester.getUsername() : "system")
                .notes(notes)
                .build());
        addHistory(req, 1, "SUBMITTED", requester, notes);
        return req;
    }

    @Transactional
    public void recordDecision(String entityType, String entityId, boolean approved, User actor, String note) {
        ApprovalRequest req = requestRepository.findByEntityTypeAndEntityId(entityType, entityId).orElse(null);
        if (req == null) {
            return;
        }
        if (ApprovalRequest.STATUS_APPROVED.equals(req.getStatus())
                || ApprovalRequest.STATUS_REJECTED.equals(req.getStatus())) {
            return;
        }
        req.setStatus(approved ? ApprovalRequest.STATUS_APPROVED : ApprovalRequest.STATUS_REJECTED);
        req.setResolvedBy(actor);
        req.setResolvedByUsername(actor != null ? actor.getUsername() : "system");
        req.setResolvedAt(LocalDateTime.now());
        requestRepository.save(req);
        addHistory(req, req.getCurrentLevel(), approved ? "APPROVED" : "REJECTED", actor, note);
    }

    /**
     * Checks if a workflow approval record exists and is still unresolved or rejected.
     */
    @Transactional(readOnly = true)
    public boolean hasUnapprovedRequest(String entityType, String entityId) {
        return requestRepository.findByEntityTypeAndEntityId(entityType, entityId)
                .map(req -> !ApprovalRequest.STATUS_APPROVED.equals(req.getStatus()))
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public Page<Map<String, Object>> pending(String entityType, Pageable pageable) {
        String branchId = BranchContext.getCurrentBranchId();
        return requestRepository.findPendingInBranch(branchId, blankToNull(entityType), pageable)
                .map(this::toMap);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> history(Long requestId) {
        ApprovalRequest req = findAuthorizedRequest(requestId);
        return historyRepository.findByApprovalRequestIdOrderByCreatedAtAsc(req.getId()).stream()
                .map(h -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", h.getId());
                    m.put("level", h.getLevel());
                    m.put("action", h.getAction());
                    m.put("actorUsername", h.getActorUsername());
                    m.put("note", h.getNote());
                    m.put("correlationId", h.getCorrelationId());
                    m.put("createdAt", h.getCreatedAt());
                    return m;
                }).toList();
    }

    @Transactional
    public Map<String, Object> delegate(Long requestId, Long targetUserId, String note) {
        ApprovalRequest req = findAuthorizedRequestForUpdate(requestId);
        ensurePending(req);
        User actor = currentUser();
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new EntityNotFoundException("Target user not found: " + targetUserId));
        if (!Objects.equals(TenantContext.getCurrentTenantId(), target.getTenantId())) {
            throw new AccessDeniedException("Cannot delegate approval outside your organization.");
        }
        req.setDelegatedTo(target);
        requestRepository.save(req);
        addHistory(req, req.getCurrentLevel(), "DELEGATED", actor,
                "Delegated to " + target.getUsername() + (note == null ? "" : " — " + note));
        auditLogService.log(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "APPROVAL_DELEGATED", req.getEntityType(), req.getEntityId(),
                "Delegated approval request #" + req.getId() + " to " + target.getUsername());
        return toMap(req);
    }

    @Transactional
    public Map<String, Object> escalate(Long requestId, String reason) {
        ApprovalRequest req = findAuthorizedRequestForUpdate(requestId);
        ensurePending(req);
        User actor = currentUser();
        req.setEscalated(true);
        req.setStatus(ApprovalRequest.STATUS_ESCALATED);
        req.setEscalationReason(reason);
        requestRepository.save(req);
        addHistory(req, req.getCurrentLevel(), "ESCALATED", actor, reason);
        auditLogService.log(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "APPROVAL_ESCALATED", req.getEntityType(), req.getEntityId(),
                "Escalated approval request #" + req.getId() + (reason == null ? "" : ": " + reason));
        return toMap(req);
    }

    @Transactional(readOnly = true)
    public List<ApprovalPolicy> listPolicies() {
        return policyRepository.findAll();
    }

    @Transactional
    public ApprovalPolicy upsertPolicy(String entityType, String requiredPermission,
                                       BigDecimal thresholdAmount, Integer requiredLevels,
                                       Boolean makerCheckerEnforced, Boolean active) {
        String key = entityType.trim().toUpperCase(Locale.ROOT);
        ApprovalPolicy policy = policyRepository.findByEntityTypeIgnoreCase(key)
                .orElseGet(() -> ApprovalPolicy.builder().entityType(key).build());
        if (requiredPermission != null && !requiredPermission.isBlank()) {
            policy.setRequiredPermission(requiredPermission.trim().toUpperCase(Locale.ROOT));
        } else if (policy.getRequiredPermission() == null) {
            policy.setRequiredPermission("SYSTEM_SETTINGS_MANAGE");
        }
        if (thresholdAmount != null) policy.setThresholdAmount(thresholdAmount);
        if (requiredLevels != null) policy.setRequiredLevels(Math.max(1, requiredLevels));
        if (makerCheckerEnforced != null) policy.setMakerCheckerEnforced(makerCheckerEnforced);
        if (active != null) policy.setActive(active);
        ApprovalPolicy saved = policyRepository.save(policy);
        User actor = currentUser();
        auditLogService.log(actor != null ? actor.getId() : null,
                actor != null ? actor.getUsername() : "system",
                "APPROVAL_POLICY_UPDATED", "APPROVAL_POLICY", key,
                "levels=" + saved.getRequiredLevels() + ", makerChecker=" + saved.isMakerCheckerEnforced());
        return saved;
    }

    private ApprovalRequest findAuthorizedRequest(Long id) {
        ApprovalRequest req = requestRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Approval request not found: " + id));
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null && req.getBranch() != null && !branchId.equals(req.getBranch().getId())) {
            throw new EntityNotFoundException("Approval request not found: " + id);
        }
        return req;
    }

    private ApprovalRequest findAuthorizedRequestForUpdate(Long id) {
        ApprovalRequest req = requestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Approval request not found: " + id));
        String branchId = BranchContext.getCurrentBranchId();
        if (branchId != null && req.getBranch() != null && !branchId.equals(req.getBranch().getId())) {
            throw new EntityNotFoundException("Approval request not found: " + id);
        }
        return req;
    }

    private void ensurePending(ApprovalRequest req) {
        if (!ApprovalRequest.STATUS_PENDING.equals(req.getStatus())
                && !ApprovalRequest.STATUS_ESCALATED.equals(req.getStatus())) {
            throw new IllegalStateException("Approval request is already " + req.getStatus());
        }
    }

    private void addHistory(ApprovalRequest req, int level, String action, User actor, String note) {
        historyRepository.save(ApprovalHistory.builder()
                .approvalRequest(req)
                .level(level)
                .action(action)
                .actor(actor)
                .actorUsername(actor != null ? actor.getUsername() : "system")
                .note(note)
                .correlationId(MDC.get(RequestIdFilter.MDC_REQUEST_ID_KEY))
                .build());
    }

    private Map<String, Object> toMap(ApprovalRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("entityType", r.getEntityType());
        m.put("entityId", r.getEntityId());
        m.put("reference", r.getReference());
        m.put("amount", r.getAmount());
        m.put("status", r.getStatus());
        m.put("currentLevel", r.getCurrentLevel());
        m.put("requiredLevels", r.getRequiredLevels());
        m.put("branchId", r.getBranch() != null ? r.getBranch().getId() : null);
        m.put("requestedByUsername", r.getRequestedByUsername());
        m.put("requestedAt", r.getRequestedAt());
        m.put("resolvedByUsername", r.getResolvedByUsername());
        m.put("resolvedAt", r.getResolvedAt());
        m.put("delegatedToUsername", r.getDelegatedTo() != null ? r.getDelegatedTo().getUsername() : null);
        m.put("escalated", r.isEscalated());
        m.put("escalationReason", r.getEscalationReason());
        m.put("notes", r.getNotes());
        return m;
    }

    private User currentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return null;
        return userRepository.findByEmail(auth.getName())
                .or(() -> userRepository.findByUsername(auth.getName()))
                .orElse(null);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
