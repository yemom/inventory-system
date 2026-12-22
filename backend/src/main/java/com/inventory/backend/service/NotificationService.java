package com.inventory.backend.service;

import com.inventory.backend.dto.NotificationDTO;
import com.inventory.backend.model.ApprovalRequest;
import com.inventory.backend.model.Expense;
import com.inventory.backend.model.HrLeaveRequest;
import com.inventory.backend.model.PayrollPeriod;
import com.inventory.backend.model.ProductionOrder;
import com.inventory.backend.model.ReturnOrder;
import com.inventory.backend.model.User;
import com.inventory.backend.repository.ApprovalRequestRepository;
import com.inventory.backend.repository.ExpenseRepository;
import com.inventory.backend.repository.HrLeaveRequestRepository;
import com.inventory.backend.repository.PayrollPeriodRepository;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.ProductionOrderRepository;
import com.inventory.backend.repository.PurchaseOrderRepository;
import com.inventory.backend.repository.ReturnOrderRepository;
import com.inventory.backend.repository.UserRepository;
import com.inventory.backend.security.RolePermissionCatalog;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds a live, role- and permission-scoped notification feed directly from
 * persisted operational records.
 *
 * <p>No user ever receives notifications for data their role is not permitted
 * to view: every source query is gated by the caller's granted authorities.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final int PER_SOURCE_LIMIT = 5;

    private final ProductRepository productRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final ExpenseRepository expenseRepository;
    private final ReturnOrderRepository returnOrderRepository;
    private final HrLeaveRequestRepository hrLeaveRequestRepository;
    private final PayrollPeriodRepository payrollPeriodRepository;
    private final ProductionOrderRepository productionOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public NotificationDTO.FeedResponse getNotifications() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Set<String> authorities = auth == null
                ? Set.of()
                : auth.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .collect(Collectors.toSet());

        String role = resolveCurrentRole(auth);
        String branchId = BranchContext.getCurrentBranchId();
        boolean isSuperAdmin = RolePermissionCatalog.SUPER_ADMIN.equals(role);

        List<NotificationDTO> items = new ArrayList<>();

        // 1. Approval queue alerts (Managers, Supervisors, Super Admin, Accountants, etc.)
        if (isSuperAdmin || hasAny(authorities,
                "SALE_VOID_APPROVE", "SALE_REFUND_APPROVE", "STOCK_ADJUSTMENT_APPROVE",
                "EXPENSE_APPROVE", "RETURN_APPROVE", "PURCHASE_APPROVE", "AUDIT_LOG_VIEW")) {
            addApprovalNotifications(items, branchId, authorities, isSuperAdmin);
        }

        // 2. Inventory low-stock / out-of-stock alerts
        if (isSuperAdmin || hasAny(authorities,
                "INVENTORY_READ", "PRODUCT_READ", "LOW_STOCK_REPORT_VIEW")) {
            addInventoryNotifications(items);
        }

        // 3. Pending expenses (Finance / Accountant / Manager / Super Admin)
        if (isSuperAdmin || hasAny(authorities, "EXPENSE_APPROVE")) {
            addExpenseNotifications(items, branchId);
        }

        // 4. Pending returns (Supervisor / Manager / Super Admin)
        if (isSuperAdmin || hasAny(authorities, "RETURN_APPROVE")) {
            addReturnNotifications(items, branchId);
        }

        // 5. Pending HR leave requests (HR / Manager / Super Admin)
        if (isSuperAdmin || RolePermissionCatalog.HR.equals(role)
                || hasAny(authorities, "STAFF_VIEW", "USER_READ")) {
            addHrLeaveNotifications(items, branchId);
        }

        // 6. Draft payroll periods (Payroll / Accountant / HR / Manager / Super Admin)
        if (isSuperAdmin || RolePermissionCatalog.ACCOUNTANT.equals(role)
                || RolePermissionCatalog.HR.equals(role)
                || hasAny(authorities, "PAYROLL_SUMMARY_VIEW", "PAYROLL_MANAGE")) {
            addPayrollNotifications(items);
        }

        // 7. Planned / in-progress production orders (Manufacturing / Manager / Super Admin)
        if (isSuperAdmin || RolePermissionCatalog.MANUFACTURING.equals(role)) {
            addManufacturingNotifications(items, branchId);
        }

        // 8. Purchase orders summary (Manager / Inventory / Accountant / Super Admin)
        if (isSuperAdmin || hasAny(authorities, "PURCHASE_APPROVE", "PURCHASE_READ")) {
            addPurchaseNotifications(items, branchId);
        }

        items.sort(Comparator
                .comparingInt((NotificationDTO n) -> severityRank(n.getSeverity()))
                .thenComparing(n -> n.getCreatedAt() != null ? n.getCreatedAt() : LocalDateTime.MIN,
                        Comparator.reverseOrder()));

        return NotificationDTO.FeedResponse.builder()
                .totalCount(items.size())
                .role(role)
                .generatedAt(LocalDateTime.now())
                .items(items)
                .build();
    }

    private void addApprovalNotifications(List<NotificationDTO> items, String branchId,
                                          Set<String> authorities, boolean isSuperAdmin) {
        Page<ApprovalRequest> pending = approvalRequestRepository.findPendingInBranch(
                branchId, null, PageRequest.of(0, 20));
        int added = 0;
        for (ApprovalRequest req : pending.getContent()) {
            if (!canSeeApprovalType(req.getEntityType(), authorities, isSuperAdmin)) {
                continue;
            }
            if (added >= PER_SOURCE_LIMIT) {
                break;
            }
            String ref = req.getReference() != null && !req.getReference().isBlank()
                    ? req.getReference()
                    : "#" + req.getEntityId();
            String href = approvalHref(req.getEntityType());
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("reference", ref);
            params.put("type", req.getEntityType());
            params.put("requester", req.getRequestedByUsername() != null ? req.getRequestedByUsername() : "—");
            boolean escalated = ApprovalRequest.STATUS_ESCALATED.equalsIgnoreCase(req.getStatus());

            items.add(NotificationDTO.builder()
                    .id("approval-" + req.getId())
                    .category("APPROVAL")
                    .severity(escalated ? "CRITICAL" : "WARNING")
                    .title(escalated ? "Escalated approval request" : "Pending approval request")
                    .message(req.getEntityType() + " " + ref + " awaiting approval.")
                    .titleKey(escalated ? "notifications.approvalEscalatedTitle" : "notifications.approvalPendingTitle")
                    .messageKey("notifications.approvalPendingMessage")
                    .params(params)
                    .href(href)
                    .createdAt(req.getRequestedAt())
                    .build());
            added++;
        }
    }

    private void addInventoryNotifications(List<NotificationDTO> items) {
        long outOfStock = productRepository.countOutOfStock();
        if (outOfStock > 0) {
            Map<String, Object> params = Map.of("count", outOfStock);
            items.add(NotificationDTO.builder()
                    .id("inventory-out-of-stock-" + outOfStock)
                    .category("INVENTORY")
                    .severity("CRITICAL")
                    .title("Out of stock products")
                    .message(outOfStock + " active product(s) are completely out of stock.")
                    .titleKey("notifications.outOfStockTitle")
                    .messageKey("notifications.outOfStockMessage")
                    .params(params)
                    .href("/inventory")
                    .count((int) Math.min(outOfStock, Integer.MAX_VALUE))
                    .createdAt(LocalDateTime.now())
                    .build());
        }

        long lowStock = productRepository.countLowStock();
        if (lowStock > 0) {
            Map<String, Object> params = Map.of("count", lowStock);
            items.add(NotificationDTO.builder()
                    .id("inventory-low-stock-" + lowStock)
                    .category("INVENTORY")
                    .severity("WARNING")
                    .title("Low stock alert")
                    .message(lowStock + " active product(s) are at or below reorder level.")
                    .titleKey("notifications.lowStockTitle")
                    .messageKey("notifications.lowStockMessage")
                    .params(params)
                    .href("/inventory")
                    .count((int) Math.min(lowStock, Integer.MAX_VALUE))
                    .createdAt(LocalDateTime.now())
                    .build());
        }
    }

    private void addExpenseNotifications(List<NotificationDTO> items, String branchId) {
        Page<Expense> pending = expenseRepository.findPendingInBranch(
                "PENDING", branchId, PageRequest.of(0, PER_SOURCE_LIMIT));
        if (pending.getTotalElements() > 0) {
            Map<String, Object> params = Map.of("count", pending.getTotalElements());
            LocalDateTime latest = pending.getContent().stream()
                    .map(Expense::getCreatedAt)
                    .filter(d -> d != null)
                    .max(LocalDateTime::compareTo)
                    .orElse(LocalDateTime.now());
            items.add(NotificationDTO.builder()
                    .id("finance-pending-expenses-" + pending.getTotalElements())
                    .category("FINANCE")
                    .severity("WARNING")
                    .title("Expenses awaiting approval")
                    .message(pending.getTotalElements() + " expense claim(s) need approval.")
                    .titleKey("notifications.pendingExpensesTitle")
                    .messageKey("notifications.pendingExpensesMessage")
                    .params(params)
                    .href("/finance/expenses")
                    .count((int) Math.min(pending.getTotalElements(), Integer.MAX_VALUE))
                    .createdAt(latest)
                    .build());
        }
    }

    private void addReturnNotifications(List<NotificationDTO> items, String branchId) {
        Page<ReturnOrder> pending = returnOrderRepository.findPendingInBranch(
                "PENDING", branchId, PageRequest.of(0, PER_SOURCE_LIMIT));
        if (pending.getTotalElements() > 0) {
            Map<String, Object> params = Map.of("count", pending.getTotalElements());
            LocalDateTime latest = pending.getContent().stream()
                    .map(ReturnOrder::getCreatedAt)
                    .filter(d -> d != null)
                    .max(LocalDateTime::compareTo)
                    .orElse(LocalDateTime.now());
            items.add(NotificationDTO.builder()
                    .id("returns-pending-" + pending.getTotalElements())
                    .category("SALES")
                    .severity("WARNING")
                    .title("Returns awaiting decision")
                    .message(pending.getTotalElements() + " return request(s) are pending review.")
                    .titleKey("notifications.pendingReturnsTitle")
                    .messageKey("notifications.pendingReturnsMessage")
                    .params(params)
                    .href("/sales/returns")
                    .count((int) Math.min(pending.getTotalElements(), Integer.MAX_VALUE))
                    .createdAt(latest)
                    .build());
        }
    }

    private void addHrLeaveNotifications(List<NotificationDTO> items, String branchId) {
        List<HrLeaveRequest> all = branchId != null
                ? hrLeaveRequestRepository.findByBranch_IdOrderByCreatedAtDesc(branchId)
                : hrLeaveRequestRepository.findAllByOrderByCreatedAtDesc();
        List<HrLeaveRequest> pending = all.stream()
                .filter(l -> "PENDING".equalsIgnoreCase(l.getStatus()))
                .toList();
        if (!pending.isEmpty()) {
            Map<String, Object> params = Map.of("count", pending.size());
            items.add(NotificationDTO.builder()
                    .id("hr-pending-leave-" + pending.size())
                    .category("HR")
                    .severity("INFO")
                    .title("Pending leave requests")
                    .message(pending.size() + " staff leave request(s) await review.")
                    .titleKey("notifications.pendingLeaveTitle")
                    .messageKey("notifications.pendingLeaveMessage")
                    .params(params)
                    .href("/hr")
                    .count(pending.size())
                    .createdAt(pending.get(0).getCreatedAt())
                    .build());
        }
    }

    private void addPayrollNotifications(List<NotificationDTO> items) {
        List<PayrollPeriod> drafts = payrollPeriodRepository.findAllByOrderByYearDescMonthDesc().stream()
                .filter(p -> "DRAFT".equalsIgnoreCase(p.getStatus()))
                .toList();
        if (!drafts.isEmpty()) {
            PayrollPeriod latest = drafts.get(0);
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("count", drafts.size());
            params.put("period", String.format("%04d-%02d", latest.getYear(), latest.getMonth()));
            items.add(NotificationDTO.builder()
                    .id("payroll-draft-" + drafts.size() + "-" + latest.getId())
                    .category("PAYROLL")
                    .severity("INFO")
                    .title("Draft payroll period")
                    .message(drafts.size() + " draft payroll period(s) ready for review (" + params.get("period") + ").")
                    .titleKey("notifications.draftPayrollTitle")
                    .messageKey("notifications.draftPayrollMessage")
                    .params(params)
                    .href("/payroll")
                    .count(drafts.size())
                    .createdAt(LocalDateTime.now())
                    .build());
        }
    }

    private void addManufacturingNotifications(List<NotificationDTO> items, String branchId) {
        List<ProductionOrder> orders = branchId != null
                ? productionOrderRepository.findByBranch_IdOrderByCreatedAtDesc(branchId)
                : productionOrderRepository.findAllByOrderByCreatedAtDesc();
        List<ProductionOrder> open = orders.stream()
                .filter(o -> "PLANNED".equalsIgnoreCase(o.getStatus())
                        || "IN_PROGRESS".equalsIgnoreCase(o.getStatus()))
                .toList();
        if (!open.isEmpty()) {
            Map<String, Object> params = Map.of("count", open.size());
            items.add(NotificationDTO.builder()
                    .id("manufacturing-open-" + open.size())
                    .category("MANUFACTURING")
                    .severity("INFO")
                    .title("Open production orders")
                    .message(open.size() + " production order(s) are planned or in progress.")
                    .titleKey("notifications.openProductionTitle")
                    .messageKey("notifications.openProductionMessage")
                    .params(params)
                    .href("/manufacturing")
                    .count(open.size())
                    .createdAt(LocalDateTime.now())
                    .build());
        }
    }

    private void addPurchaseNotifications(List<NotificationDTO> items, String branchId) {
        long pendingPos = purchaseOrderRepository.findAllWithDetailsInBranch(
                        branchId, PageRequest.of(0, 50)).stream()
                .filter(po -> "PENDING".equalsIgnoreCase(po.getStatus())
                        || "ORDERED".equalsIgnoreCase(po.getStatus())
                        || "PARTIALLY_RECEIVED".equalsIgnoreCase(po.getStatus()))
                .count();
        if (pendingPos > 0) {
            Map<String, Object> params = Map.of("count", pendingPos);
            items.add(NotificationDTO.builder()
                    .id("purchases-open-" + pendingPos)
                    .category("PURCHASES")
                    .severity("INFO")
                    .title("Open purchase orders")
                    .message(pendingPos + " purchase order(s) are awaiting receipt or completion.")
                    .titleKey("notifications.openPurchasesTitle")
                    .messageKey("notifications.openPurchasesMessage")
                    .params(params)
                    .href("/purchases")
                    .count((int) Math.min(pendingPos, Integer.MAX_VALUE))
                    .createdAt(LocalDateTime.now())
                    .build());
        }
    }

    private boolean canSeeApprovalType(String entityType, Set<String> authorities, boolean isSuperAdmin) {
        if (isSuperAdmin || authorities.contains("AUDIT_LOG_VIEW")) {
            return true;
        }
        if (entityType == null) {
            return false;
        }
        String t = entityType.toUpperCase();
        if (t.contains("VOID")) return authorities.contains("SALE_VOID_APPROVE");
        if (t.contains("REFUND")) return authorities.contains("SALE_REFUND_APPROVE");
        if (t.contains("STOCK") || t.contains("ADJUST")) return authorities.contains("STOCK_ADJUSTMENT_APPROVE");
        if (t.contains("EXPENSE")) return authorities.contains("EXPENSE_APPROVE");
        if (t.contains("RETURN")) return authorities.contains("RETURN_APPROVE");
        if (t.contains("PURCHASE")) return authorities.contains("PURCHASE_APPROVE");
        return false;
    }

    private String approvalHref(String entityType) {
        if (entityType == null) return "/approvals";
        String t = entityType.toUpperCase();
        if (t.contains("STOCK") || t.contains("ADJUST")) return "/inventory/approvals";
        if (t.contains("VOID") || t.contains("REFUND")) return "/sales/approvals";
        if (t.contains("EXPENSE")) return "/finance/expenses";
        if (t.contains("RETURN")) return "/sales/returns";
        if (t.contains("PURCHASE")) return "/purchases";
        return "/approvals";
    }

    private String resolveCurrentRole(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            return "USER";
        }
        return userRepository.findByUsername(auth.getName())
                .map(User::getRole)
                .map(r -> r.getName())
                .orElse("USER");
    }

    private boolean hasAny(Set<String> authorities, String... required) {
        for (String r : required) {
            if (authorities.contains(r)) {
                return true;
            }
        }
        return false;
    }

    private int severityRank(String severity) {
        if ("CRITICAL".equalsIgnoreCase(severity)) return 0;
        if ("WARNING".equalsIgnoreCase(severity)) return 1;
        return 2;
    }
}
