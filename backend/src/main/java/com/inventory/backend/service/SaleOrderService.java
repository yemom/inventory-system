package com.inventory.backend.service;

import com.inventory.backend.dto.*;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SaleOrderService {

    private final SaleOrderRepository saleOrderRepository;
    private final ProductRepository productRepository;
    private final StockMovementRepository stockMovementRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogService auditLogService;
    private final StockLedgerService ledger;
    private final WarehouseStockService warehouseStockService;
    private final POSContextService posContextService;
    private final WalkInCustomerService walkInCustomerService;
    private final AccountingService accountingService;
    private final WarehouseRepository warehouseRepository;
    private final OrganizationRepository organizationRepository;
    private final ApprovalService approvalService;
    private final StockReservationService stockReservationService;
    private final StockReservationRepository stockReservationRepository;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * The sales the caller is allowed to see.
     *
     * <p>{@code SALE_READ} alone means "sales you can look at", not "every sale
     * in the business". Holding {@code SALES_REPORT_VIEW} is what widens it: that
     * permission exists precisely to see the whole picture, so a Cashier — who
     * has the first but not the second — sees only their own transactions and
     * everyone else's takings stay out of reach.
     *
     * <p>This is enforced here rather than by hiding the column in the UI,
     * because a Cashier with a valid token can call this endpoint directly.
     */
    @Transactional(readOnly = true)
    public Page<SaleOrderDTO> listSales(Pageable pageable) {
        return listSales(pageable, null, null, null, null, null);
    }

    /**
     * The sales the caller is allowed to see, filtered in the database.
     *
     * <p>The filters are applied by the query rather than by dropping rows in
     * Java, so a page of ten matching orders is a page of ten orders — not the
     * tenth page of the whole ledger with most of it discarded afterwards.
     */
    @Transactional(readOnly = true)
    public Page<SaleOrderDTO> listSales(Pageable pageable, String search,
                                        String status, String paymentStatus) {
        return listSales(pageable, search, status, paymentStatus, null, null);
    }

    @Transactional(readOnly = true)
    public Page<SaleOrderDTO> listSales(Pageable pageable, String search,
                                        String status, String paymentStatus,
                                        LocalDate from, LocalDate to) {
        return listSales(pageable, search, status, paymentStatus, null, null, from, to);
    }

    @Transactional(readOnly = true)
    public Page<SaleOrderDTO> listSales(Pageable pageable, String search,
                                        String status, String paymentStatus,
                                        String branchId, Long warehouseId,
                                        LocalDate from, LocalDate to) {
        User actor = currentUser();
        String term = blankToNull(search);
        String statusFilter = blankToNull(status);
        String paymentFilter = blankToNull(paymentStatus);
        // The authenticated context is authoritative. A query parameter may
        // never widen a view; branch selection comes from the validated header.
        String selectedBranchId = BranchContext.getCurrentBranchId();
        LocalDateTime fromDt = from != null ? from.atStartOfDay() : null;
        LocalDateTime toDt = to != null ? to.atTime(LocalTime.MAX) : null;

        if (!canSeeEveryonesSales(actor)) {
            // An anonymous caller sees nothing; a real one sees their own page,
            // with a count computed over their own rows. Reusing the table-wide
            // count would leak the size of the ledger through the pagination
            // metadata even when every row is filtered out of the page.
            if (actor == null) {
                return new PageImpl<>(List.of(), pageable, 0);
            }
            return saleOrderRepository
                    .searchBySellerWithDetails(actor.getId(), selectedBranchId, term, statusFilter,
                            paymentFilter, fromDt, toDt, pageable)
                    .map(this::toDTO);
        }

        // Fetch-joined, so the DTO mapper does not become one query per order's
        // items. The count comes from the same query, which is what makes the
        // pagination metadata agree with the filters actually applied.
        return saleOrderRepository
                .searchWithDetails(term, statusFilter, paymentFilter, selectedBranchId, warehouseId,
                        fromDt, toDt, pageable)
                .map(this::toDTO);
    }

    /** An empty or whitespace-only filter means "no filter", not "match nothing". */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Whether this caller may read sales recorded by other people.
     *
     * <p>Super Admin resolves to every permission, so it qualifies without a
     * special case here.
     */
    private boolean canSeeEveryonesSales(User actor) {
        return holdsAuthority("SALES_REPORT_VIEW") || holdsAuthority("REPORT_VIEW");
    }

    /** Whether the caller's token carries an authority, Super Admin included. */
    private boolean holdsAuthority(String authority) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
    }

    /**
     * One sale, if the caller is allowed to see it.
     *
     * <p>Same rule as {@link #listSales}: without the wider reporting
     * permission, a sale that belongs to somebody else is reported as missing
     * rather than returned. Saying "not found" rather than "forbidden" avoids
     * confirming that a given order number exists to someone who may not see it.
     */
    @Transactional(readOnly = true)
    public SaleOrderDTO getSale(Long id) {
        SaleOrder order = findSaleInSelectedBranch(id)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Sale not found: id=" + id));

        requireVisibleSale(currentUser(), order);
        return toDTO(order);
    }

    // ── Void and refund approvals ──────────────────────────────────────────────
    // A cashier may need to undo a sale, but may not do so unilaterally: the
    // goods are already off the shelf and the money may already be banked. So the
    // cashier raises a request and a Supervisor or Manager decides. The request
    // state lives on the order rather than in a side table, because there is
    // exactly one open void and one open refund per sale and both need to be
    // visible on the order the cashier is looking at.

    /**
     * Sales awaiting a void or refund decision.
     *
     * <p>Read-only: this backs a screen, and the decision itself goes through
     * {@link #approveVoid}/{@link #rejectVoid} and the refund equivalents, which
     * re-check that the request is still pending. Listing is deliberately not an
     * approval, so seeing the queue changes nothing.
     */
    @Transactional(readOnly = true)
    public Page<SaleOrderDTO> listAwaitingApproval(Pageable pageable) {
        return saleOrderRepository
                .findAwaitingApprovalInBranch(StockMovement.Status.PENDING,
                        BranchContext.getCurrentBranchId(), pageable)
                .map(this::toDTO);
    }

    /**
     * Raises a request to void a sale. Requires {@code SALE_VOID_REQUEST};
     * accepting it requires {@code SALE_VOID_APPROVE}.
     */
    @Transactional
    public SaleOrderDTO requestVoid(Long id, String reason) {
        SaleOrder order = loadForApproval(id);
        User actor = currentUser();
        requireVisibleSale(actor, order);
        order.setVoidStatus(StockMovement.Status.PENDING);
        order.setVoidReason(reason);
        order.setVoidRequestedBy(actor);
        order.setVoidRequestedAt(java.time.LocalDateTime.now());
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordSubmission("SALE_VOID", String.valueOf(saved.getId()),
                saved.getOrderNumber(), saved.getFinalAmount(), saved.getBranch(), actor, reason);
        logApproval(actor, "SALE_VOID_REQUESTED", saved, reason);
        return toDTO(saved);
    }

    /**
     * Accepts a pending void: the sale is cancelled and its stock goes back.
     *
     * <p>Restocking uses the same per-warehouse stock service as a sale, so the
     * ledger and the warehouse split cannot drift apart when a sale is undone.
     */
    @Transactional
    public SaleOrderDTO approveVoid(Long id, String note) {
        SaleOrder order = loadForApproval(id);
        requirePending(order.getVoidStatus(), "void");
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getVoidRequestedBy(), actor, "SALE_VOID");

        boolean pendingChapaNeverDeducted = "CHAPA".equalsIgnoreCase(order.getPaymentMethod())
                && stockReservationRepository.existsBySaleOrderIdAndStatus(order.getId(), StockReservation.STATUS_ACTIVE)
                && stockMovementRepository.countByMovementGroup("SALE-" + order.getId()) == 0;
        if (pendingChapaNeverDeducted) {
            stockReservationService.releaseReservationsForSale(
                    order.getId(), StockReservation.STATUS_RELEASED, "SALE_VOIDED", "VOID_APPROVAL", actor);
        } else {
            restock(order, actor);
        }

        order.setStatus("CANCELLED");
        order.setPaymentStatus(pendingChapaNeverDeducted ? "UNPAID" : "REFUNDED");
        order.setVoidStatus(StockMovement.Status.APPROVED);
        order.setVoidApprovedBy(actor);
        order.setVoidApprovedAt(java.time.LocalDateTime.now());
        order.setVoidReviewNote(note);
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordDecision("SALE_VOID", String.valueOf(saved.getId()), true, actor, note);
        if (!pendingChapaNeverDeducted) {
            accountingService.postSaleReversalJournal(saved, "VOID", actor);
        }
        if (saved.getCustomer() != null && !Boolean.TRUE.equals(saved.getWalkIn())) {
            BigDecimal wasUnpaid = nz(saved.getFinalAmount()).subtract(nz(saved.getAmountPaid())).max(BigDecimal.ZERO);
            if (wasUnpaid.signum() > 0) {
                Customer cust = saved.getCustomer();
                cust.setOutstandingBalance(nz(cust.getOutstandingBalance()).subtract(wasUnpaid).max(BigDecimal.ZERO));
                customerRepository.save(cust);
            }
        }

        logApproval(actor, "SALE_VOID_APPROVED", saved, note);
        return toDTO(saved);
    }

    /** Refuses a pending void. The sale and its stock are untouched. */
    @Transactional
    public SaleOrderDTO rejectVoid(Long id, String note) {
        SaleOrder order = loadForApproval(id);
        requirePending(order.getVoidStatus(), "void");
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getVoidRequestedBy(), actor, "SALE_VOID");
        order.setVoidStatus(StockMovement.Status.REJECTED);
        order.setVoidApprovedBy(actor);
        order.setVoidApprovedAt(java.time.LocalDateTime.now());
        order.setVoidReviewNote(note);
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordDecision("SALE_VOID", String.valueOf(saved.getId()), false, actor, note);
        logApproval(actor, "SALE_VOID_REJECTED", saved, note);
        return toDTO(saved);
    }

    /** Raises a request to refund a sale. Requires {@code SALE_REFUND_REQUEST}. */
    @Transactional
    public SaleOrderDTO requestRefund(Long id, String reason) {
        SaleOrder order = loadForApproval(id);
        User actor = currentUser();
        requireVisibleSale(actor, order);
        order.setRefundStatus(StockMovement.Status.PENDING);
        order.setRefundReason(reason);
        order.setRefundRequestedBy(actor);
        order.setRefundRequestedAt(java.time.LocalDateTime.now());
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordSubmission("SALE_REFUND", String.valueOf(saved.getId()),
                saved.getOrderNumber(), saved.getFinalAmount(), saved.getBranch(), actor, reason);
        logApproval(actor, "SALE_REFUND_REQUESTED", saved, reason);
        return toDTO(saved);
    }

    /**
     * Accepts a pending refund: stock goes back and the payment is marked
     * refunded. The sale itself stays on record rather than being deleted —
     * a refunded sale is still a sale that happened.
     */
    @Transactional
    public SaleOrderDTO approveRefund(Long id, String note) {
        SaleOrder order = loadForApproval(id);
        requirePending(order.getRefundStatus(), "refund");
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getRefundRequestedBy(), actor, "SALE_REFUND");

        restock(order, actor);

        order.setPaymentStatus("REFUNDED");
        order.setRefundStatus(StockMovement.Status.APPROVED);
        order.setRefundApprovedBy(actor);
        order.setRefundApprovedAt(java.time.LocalDateTime.now());
        order.setRefundReviewNote(note);
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordDecision("SALE_REFUND", String.valueOf(saved.getId()), true, actor, note);
        accountingService.postSaleReversalJournal(saved, "REFUND", actor);

        logApproval(actor, "SALE_REFUND_APPROVED", saved, note);
        return toDTO(saved);
    }

    /** Refuses a pending refund. Nothing changes. */
    @Transactional
    public SaleOrderDTO rejectRefund(Long id, String note) {
        SaleOrder order = loadForApproval(id);
        requirePending(order.getRefundStatus(), "refund");
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getRefundRequestedBy(), actor, "SALE_REFUND");
        order.setRefundStatus(StockMovement.Status.REJECTED);
        order.setRefundApprovedBy(actor);
        order.setRefundApprovedAt(java.time.LocalDateTime.now());
        order.setRefundReviewNote(note);
        SaleOrder saved = saleOrderRepository.save(order);
        approvalService.recordDecision("SALE_REFUND", String.valueOf(saved.getId()), false, actor, note);
        logApproval(actor, "SALE_REFUND_REJECTED", saved, note);
        return toDTO(saved);
    }

    /**
     * Refuses a sale the caller is not entitled to see.
     *
     * <p>Both request endpoints return the whole order DTO. Without this a
     * Cashier who guessed or was handed an id could read a colleague's customer
     * name and takings through the void-request response — the very data
     * {@link #listSales} withholds from them.
     */
    private void requireVisibleSale(User actor, SaleOrder order) {
        String selectedBranchId = BranchContext.getCurrentBranchId();
        if (selectedBranchId != null && (order.getBranch() == null
                || !selectedBranchId.equals(order.getBranch().getId()))) {
            throw new jakarta.persistence.EntityNotFoundException(
                    "Sale not found: id=" + order.getId());
        }
        if (canSeeEveryonesSales(actor)) {
            return;
        }
        boolean ownSale = actor != null
                && order.getCreatedBy() != null
                && order.getCreatedBy().getId().equals(actor.getId());
        if (!ownSale) {
            throw new jakarta.persistence.EntityNotFoundException(
                    "Sale not found: id=" + order.getId());
        }
    }

    private SaleOrder loadForApproval(Long id) {
        return findSaleInSelectedBranch(id)
                .orElseThrow(() -> new IllegalArgumentException("Sale not found: id=" + id));
    }

    private java.util.Optional<SaleOrder> findSaleInSelectedBranch(Long id) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null ? saleOrderRepository.findById(id)
                : saleOrderRepository.findByIdAndBranch_Id(id, branchId);
    }

    private void requirePending(String currentStatus, String what) {
        if (!StockMovement.Status.PENDING.equals(currentStatus)) {
            throw new IllegalArgumentException(
                    "This sale has no pending " + what + " request (status: " + currentStatus + ").");
        }
    }

    /**
     * Returns each sold item to the warehouse it was taken from.
     *
     * <p>Going back to the original warehouse rather than "wherever stock is
     * available" is deliberate: putting it somewhere else would silently
     * relocate the business's inventory as a side effect of a refund.
     */
    private void restock(SaleOrder order, User actor) {
        if (order.getItems() == null) {
            return;
        }
        Warehouse warehouse = order.getWarehouse();
        if (warehouse == null) {
            warehouse = warehouseStockService.resolveDefaultWarehouse(null);
        }
        for (SaleOrderItem item : order.getItems()) {
            if (item.getProduct() == null || item.getQuantity() == null) {
                continue;
            }
            int returned = item.getQuantityReturned() != null ? item.getQuantityReturned() : 0;
            int quantity = item.getQuantity() - returned;
            if (quantity <= 0) {
                continue;
            }
            // The cost comes back with the goods, at the cost they left at.
            BigDecimal unitCost = item.getUnitCost() != null
                    ? item.getUnitCost()
                    : (item.getProduct().getPurchasePrice() != null
                        ? item.getProduct().getPurchasePrice() : BigDecimal.ZERO);

            ledger.post(StockMovement.TYPE_SALES_RETURN, item.getProduct().getId(),
                    warehouse.getId(), quantity, order.getOrderNumber(),
                    "Sale voided or refunded",
                    "Returned to stock — sale " + order.getOrderNumber()
                            + " voided or refunded",
                    unitCost, StockLedgerService.newGroup("RET-" + order.getId()),
                    StockMovement.Status.APPROVED, actor);
        }
    }

    /**
     * The cashier's branch is free text on the User row. When it maps to an
     * active warehouse, that mapping is authoritative. A single-site business
     * can still sell when its branch label differs from its warehouse name.
     * Callers without a branch may select an active warehouse explicitly; if
     * they omit it, the documented single-site fallback applies.
     */
    private Warehouse resolveSellingWarehouse(User actor, Long requestedWarehouseId) {
        String branch = actor == null ? null : trimToNull(actor.getBranch());
        if (branch != null) {
            Warehouse match = warehouseStockService.findActiveWarehouseByName(branch);
            if (match != null) {
                if (requestedWarehouseId != null && !match.getId().equals(requestedWarehouseId)) {
                    throw new BusinessRuleViolationException("BRANCH_WAREHOUSE_MISMATCH",
                            "The selected warehouse does not match your assigned branch.");
                }
                return match;
            }
            // Single-site deployments often use an operational branch label
            // that does not equal the warehouse name. There is no ambiguity in
            // that case, so preserve existing single-warehouse POS behavior.
        }
        Warehouse selected = warehouseStockService.resolveDefaultWarehouse(requestedWarehouseId);
        if (!selected.isActive()) {
            throw new IllegalArgumentException("Warehouse is inactive: id=" + selected.getId());
        }
        return selected;
    }

    private String resolveBranchName(User actor, Warehouse warehouse) {
        if (actor != null && trimToNull(actor.getBranch()) != null) {
            return actor.getBranch().trim();
        }
        return warehouse == null ? null : warehouse.getName();
    }

    private static String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        return value.trim();
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        String principal = authentication.getName();
        return userRepository.findByEmail(principal)
                .or(() -> userRepository.findByUsername(principal))
                .orElse(null);
    }

    private void logApproval(User actor, String action, SaleOrder order, String note) {
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                action, "SALE", String.valueOf(order.getId()),
                order.getOrderNumber() + (note == null || note.isBlank() ? "" : " — " + note));
    }

    /**
     * Records a sale: deducts stock from the stated warehouse, snapshots the
     * cost of the goods, and writes the payment that was actually taken.
     *
     * <p>Everything happens in one transaction. If the payment cannot be written
     * the stock comes back, because a sale that moved goods without recording
     * the money is worse than a sale that failed.
     */
    @Transactional
    public SaleOrderDTO createSale(CreateSaleOrderRequest req) {
        // 0. Idempotency: return the existing sale on duplicate submission.
        if (req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()) {
            var existing = saleOrderRepository.findByIdempotencyKey(req.getIdempotencyKey());
            if (existing.isPresent()) {
                return toDTO(existing.get());
            }
        }

        if (req.getItems() == null || req.getItems().isEmpty()) {
            throw new IllegalArgumentException("A sale must contain at least one item.");
        }

        // 1. Backend-owned security context. The browser never chooses its
        //    organization, branch, warehouse or cashier; anything it sends is
        //    only validated against this resolution.
        POSContextService.POSContext context = posContextService.resolve();
        User currentUserEntity = context.user();
        Organization organization = context.organization();
        Branch branch = context.branch();
        Warehouse warehouse = context.warehouse();
        String tenantId = organization.getTenantId();

        // Reject caller-supplied security-sensitive fields that disagree with
        // the authenticated, backend-resolved context (compatibility fields only).
        if (req.getWarehouseId() != null && !req.getWarehouseId().equals(warehouse.getId())) {
            throw new BusinessRuleViolationException("WAREHOUSE_MISMATCH",
                    "The warehouse on this request does not match your branch's assigned selling warehouse. "
                            + "Selling warehouse is resolved automatically; do not select one.");
        }
        if (req.getBranchId() != null && !req.getBranchId().equals(branch.getId())) {
            throw new BusinessRuleViolationException("BRANCH_MISMATCH",
                    "The branch on this request does not match your assigned branch.");
        }
        if (req.getOrganizationId() != null && !req.getOrganizationId().equals(tenantId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "The organization on this request does not match your organization.");
        }
        if (req.getCashierId() != null && !req.getCashierId().equals(currentUserEntity.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "The cashier on this request does not match the authenticated user.");
        }

        // 2. Build the order shell.
        SaleOrder order = new SaleOrder();
        order.setOrderNumber("SO-TMP-" + java.util.UUID.randomUUID());
        if (req.getIdempotencyKey() != null && !req.getIdempotencyKey().isBlank()) {
            order.setIdempotencyKey(req.getIdempotencyKey());
        }
        order.setTenantId(tenantId);

        // Customer association: explicit customer (non-POS) or the single
        // defined walk-in customer. The backend validates and persists it.
        boolean walkIn;
        if (req.getCustomerId() != null) {
            Customer customer = customerRepository.findById(req.getCustomerId())
                    .orElseThrow(() -> new IllegalArgumentException("Customer not found: id=" + req.getCustomerId()));
            if (customer.getTenantId() != null && !tenantId.equals(customer.getTenantId())) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "That customer belongs to a different organization.");
            }
            order.setCustomer(customer);
            order.setCustomerName((req.getCustomerName() != null && !req.getCustomerName().isBlank())
                    ? req.getCustomerName() : customer.getName());
            walkIn = false;
        } else {
            Customer walkInCustomer = walkInCustomerService.getOrCreate(tenantId);
            order.setCustomer(walkInCustomer);
            order.setCustomerName((req.getCustomerName() != null && !req.getCustomerName().isBlank())
                    ? req.getCustomerName() : POSContextService.WALK_IN_CUSTOMER_NAME);
            walkIn = true;
        }
        order.setWalkIn(walkIn);

        // Selling warehouse + branch are the backend-resolved values, persisted
        // verbatim so historical sales keep their original branch and warehouse.
        order.setWarehouse(warehouse);
        order.setBranch(branch);
        order.setBranchName(branch.getName());
        order.setCreatedBy(currentUserEntity);

        order.setDiscount(req.getDiscount() != null ? req.getDiscount() : BigDecimal.ZERO);
        order.setTax(req.getTax() != null ? req.getTax() : BigDecimal.ZERO);
        String paymentMethod = normalizePaymentMethod(req.getPaymentMethod());
        order.setPaymentMethod(paymentMethod);
        order.setCurrency(organization.getCurrency() != null ? organization.getCurrency() : "ETB");
        order.setTransactionDate(LocalDateTime.now());

        String paymentStatus = req.getPaymentStatus() != null
                ? req.getPaymentStatus().trim().toUpperCase() : "PAID";
        if (!"PAID".equals(paymentStatus) && !"UNPAID".equals(paymentStatus)) {
            throw new IllegalArgumentException(
                    "paymentStatus must be PAID or UNPAID when creating a sale; "
                            + "record partial payments through the payment endpoint.");
        }
        // Chapa is never marked paid from the frontend; only server-side Chapa
        // verification can settle it. A Chapa sale starts UNPAID.
        if ("CHAPA".equals(paymentMethod)) {
            paymentStatus = "UNPAID";
        }
        order.setPaymentStatus(paymentStatus);
        order.setStatus("UNPAID".equals(paymentStatus) ? "PENDING" : "PAID");

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal cogs = BigDecimal.ZERO;
        List<SaleOrderItem> items = new ArrayList<>();
        java.util.Map<Long, Integer> requestedQtyByProduct = new java.util.HashMap<>();

        // Deterministic lock ordering across distinct product IDs prevents deadlocks
        // when concurrent cashiers sell overlapping items in different orders.
        java.util.List<Long> sortedProductIds = req.getItems().stream()
                .filter(java.util.Objects::nonNull)
                .map(CreateSaleOrderItem::getProductId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        java.util.Map<Long, Product> lockedProducts = new java.util.HashMap<>();
        for (Long productId : sortedProductIds) {
            Product lockedProduct = productRepository.findByIdWithLock(productId)
                    .orElseThrow(() -> new IllegalArgumentException("Product not found: id=" + productId));
            lockedProducts.put(productId, lockedProduct);
            warehouseStockService.lockStock(productId, warehouse.getId());
        }

        // 3. Validate product, org, sellability, stock; recompute money
        //    server-side. Frontend totals are never trusted.
        for (CreateSaleOrderItem i : req.getItems()) {
            if (i == null || i.getProductId() == null) {
                throw new IllegalArgumentException("productId is required on every sale line.");
            }
            Product p = lockedProducts.get(i.getProductId());
            if (p == null) {
                throw new IllegalArgumentException("Product not found: id=" + i.getProductId());
            }

            if (!tenantId.equals(p.getTenantId())) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Product " + p.getName() + " belongs to a different organization.");
            }
            if (!p.isActive()) {
                throw new IllegalArgumentException("Product '" + p.getName() + "' is not active and cannot be sold.");
            }
            if (p.getSellingPrice() == null || p.getSellingPrice().signum() <= 0) {
                throw new BusinessRuleViolationException("INVALID_SELLING_PRICE",
                        "Product '" + p.getName() + "' does not have a valid selling price configured.");
            }
            if (i.getQuantity() == null || i.getQuantity() <= 0) {
                throw new IllegalArgumentException("Quantity must be at least 1 for product: " + p.getName());
            }
            if (i.getUnitPrice() == null || i.getUnitPrice().signum() <= 0) {
                throw new IllegalArgumentException("A selling price greater than zero is required for product: " + p.getName());
            }
            if (!context.permissions().contains(POSContextService.PRICE_CHANGE_APPROVE)
                    && i.getUnitPrice().compareTo(p.getSellingPrice()) != 0) {
                throw new BusinessRuleViolationException("PRICE_OVERRIDE_NOT_AUTHORIZED",
                        "Unit price for '" + p.getName() + "' does not match the catalog selling price.");
            }
            // Authorized pricing: cannot sell below the configured floor.
            if (p.getMinSellingPrice() != null && i.getUnitPrice().compareTo(p.getMinSellingPrice()) < 0) {
                throw new BusinessRuleViolationException("PRICE_BELOW_MINIMUM",
                        "Unit price for '" + p.getName() + "' is below the authorized minimum.");
            }

            BigDecimal unitCost = warehouseStockService.unitCostOf(p.getId(), warehouse.getId());
            if (unitCost == null) {
                unitCost = p.getPurchasePrice() != null ? p.getPurchasePrice() : BigDecimal.ZERO;
            }

            int available = warehouseStockService.quantityIn(p.getId(), warehouse.getId());
            int totalRequestedForProduct = requestedQtyByProduct.merge(p.getId(), i.getQuantity(), Integer::sum);
            if (available < totalRequestedForProduct) {
                throw new IllegalArgumentException(String.format(
                        "Insufficient stock for '%s' in %s. Available: %d, Requested: %d.",
                        p.getName(), warehouse.getName(), available, totalRequestedForProduct));
            }

            BigDecimal itemDiscount = i.getDiscount() != null ? i.getDiscount() : BigDecimal.ZERO;
            if (itemDiscount.signum() < 0) {
                throw new IllegalArgumentException("Line discount cannot be negative for product: " + p.getName());
            }
            BigDecimal lineGross = i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()));
            if (itemDiscount.compareTo(lineGross) > 0) {
                throw new IllegalArgumentException("Line discount cannot exceed the line total for product: " + p.getName());
            }
            enforceDiscountLimit(itemDiscount, lineGross, context, "Line discount for '" + p.getName() + "'");
            BigDecimal lineTotal = com.inventory.backend.finance.FinancialCalculations
                    .lineNet(i.getUnitPrice(), i.getQuantity(), itemDiscount);

            SaleOrderItem item = new SaleOrderItem();
            item.setSaleOrder(order);
            item.setProduct(p);
            item.setQuantity(i.getQuantity());
            item.setUnitPrice(i.getUnitPrice());
            item.setDiscount(itemDiscount);
            item.setSubtotal(lineTotal);
            item.setUnitCost(unitCost);
            item.setQuantityReturned(0);
            items.add(item);

            subtotal = subtotal.add(lineTotal);
            cogs = cogs.add(unitCost.multiply(BigDecimal.valueOf(i.getQuantity())));
        }

        order.setTotalAmount(subtotal);
        if (order.getDiscount().signum() < 0) {
            throw new IllegalArgumentException("Order discount cannot be negative.");
        }
        if (order.getDiscount().compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("The order discount cannot exceed the subtotal.");
        }
        enforceDiscountLimit(order.getDiscount(), subtotal, context, "Order discount");
        BigDecimal taxableAmount = subtotal.subtract(order.getDiscount());
        BigDecimal expectedTax = context.taxEnabled()
                ? taxableAmount.multiply(context.taxRate()).setScale(2, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
        if (req.getTax() != null && req.getTax().compareTo(expectedTax) != 0) {
            throw new BusinessRuleViolationException("POS_TAX_MISMATCH",
                    "The tax amount changed. Refresh the POS and retry the sale.");
        }
        order.setTax(expectedTax);
        BigDecimal payable = taxableAmount.add(expectedTax);
        order.setFinalAmount(payable);
        order.setCostOfGoodsSold(cogs);

        if ("UNPAID".equals(paymentStatus) && !"CHAPA".equals(paymentMethod)
                && !walkIn && order.getCustomer() != null) {
            Customer cust = order.getCustomer();
            BigDecimal limit = nz(cust.getCreditLimit());
            if (limit.signum() > 0) {
                BigDecimal currentBal = nz(cust.getOutstandingBalance());
                if (currentBal.add(payable).compareTo(limit) > 0) {
                    throw new BusinessRuleViolationException("CREDIT_LIMIT_EXCEEDED",
                            String.format("Credit sale of %s exceeds customer '%s' credit limit (%s; current balance %s).",
                                    payable.toPlainString(), cust.getName(), limit.toPlainString(), currentBal.toPlainString()));
                }
            }
            cust.setOutstandingBalance(nz(cust.getOutstandingBalance()).add(payable));
            customerRepository.save(cust);
        }

        // Cash payment handling: received amount + change. PAID cash sales
        // require sufficient tender; the recorded payable is what is owed.
        if ("CASH".equals(paymentMethod) && req.getAmountReceived() != null) {
            BigDecimal received = req.getAmountReceived();
            if (received.signum() < 0) {
                throw new IllegalArgumentException("Amount received cannot be negative.");
            }
            if ("PAID".equals(paymentStatus) && received.compareTo(payable) < 0) {
                throw new IllegalArgumentException(String.format(
                        "Insufficient payment. Payable total %s but received %s.",
                        payable.toPlainString(), received.toPlainString()));
            }
            order.setAmountReceived(received);
            order.setChangeAmount(received.subtract(payable).max(BigDecimal.ZERO));
        } else {
            order.setAmountReceived("PAID".equals(paymentStatus) ? payable : BigDecimal.ZERO);
            order.setChangeAmount(BigDecimal.ZERO);
        }
        order.setAmountPaid("PAID".equals(paymentStatus) ? payable : BigDecimal.ZERO);
        order.setItems(items);

        SaleOrder saved = saleOrderRepository.save(order);
        saved.setOrderNumber(String.format("SO-%06d", saved.getId()));
        saved = saleOrderRepository.save(saved);

        boolean chapa = "CHAPA".equalsIgnoreCase(saved.getPaymentMethod() == null ? "" : saved.getPaymentMethod());
        if (chapa) {
            // 4a. Chapa checkout: reserve stock temporarily without deducting physical on-hand
            //     inventory, and record a PENDING payment attempt. Physical deduction and
            //     accounting recognition happen ONLY after server-side Chapa verification.
            stockReservationService.reserveForSale(saved, warehouse, branch, currentUserEntity);

            Payment pendingPayment = Payment.builder()
                    .reference("PAY-CHAPA-" + java.util.UUID.randomUUID())
                    .orderReference(saved.getOrderNumber())
                    .type(Payment.DIRECTION_IN)
                    .direction(Payment.DIRECTION_IN)
                    .partyType(Payment.PARTY_CUSTOMER)
                    .customer(saved.getCustomer())
                    .saleOrder(saved)
                    .branch(branch)
                    .amount(saved.getFinalAmount())
                    .paymentMethod(FinanceService.PAYMENT_METHOD_CHAPA)
                    .status(Payment.STATUS_PENDING)
                    .journalSynced(false)
                    .transactionDate(LocalDateTime.now())
                    .notes("Pending Chapa checkout for " + saved.getOrderNumber())
                    .createdBy(currentUserEntity.getUsername())
                    .createdByUser(currentUserEntity)
                    .build();
            paymentRepository.save(pendingPayment);
        } else {
            // 4b. Immediate / credit sales: deduct inventory immediately via the stock ledger.
            String group = StockLedgerService.newGroup("SALE-" + saved.getId());
            for (SaleOrderItem item : saved.getItems()) {
                ledger.post(StockMovement.TYPE_SALE, item.getProduct().getId(), warehouse.getId(),
                        -item.getQuantity(), saved.getOrderNumber(), "Customer sale",
                        "Sale: " + saved.getOrderNumber() + " at " + warehouse.getName(),
                        item.getUnitCost(), group, StockMovement.Status.APPROVED, currentUserEntity);
            }

            // 5. Payment that was actually taken. Only money handed over is COMPLETED.
            Payment payment = Payment.builder()
                    .reference("PAY-" + saved.getOrderNumber() + "-" + saved.getId())
                    .orderReference(saved.getOrderNumber())
                    .type(Payment.DIRECTION_IN)
                    .direction(Payment.DIRECTION_IN)
                    .partyType(Payment.PARTY_CUSTOMER)
                    .customer(saved.getCustomer())
                    .saleOrder(saved)
                    .branch(branch)
                    .amount(saved.getFinalAmount())
                    .paymentMethod(saved.getPaymentMethod())
                    .status("UNPAID".equals(paymentStatus) ? Payment.STATUS_PENDING : Payment.STATUS_COMPLETED)
                    .journalSynced(!"UNPAID".equals(paymentStatus))
                    .transactionDate(LocalDateTime.now())
                    .createdBy(currentUserEntity.getUsername())
                    .createdByUser(currentUserEntity)
                    .build();
            paymentRepository.save(payment);

            // 6. Accounting: balanced double-entry, idempotent; no duplicate postings.
            accountingService.postSaleJournal(saved, currentUserEntity);
        }

        if ("UNPAID".equals(paymentStatus)) {
            saved.setAmountPaid(BigDecimal.ZERO);
            saleOrderRepository.save(saved);
        }

        return toDTO(saved);
    }

    /** Rejects discounts above the configured limit unless the user holds price-change approval. */
    private void enforceDiscountLimit(BigDecimal discount, BigDecimal base, POSContextService.POSContext context, String label) {
        if (discount == null || discount.signum() <= 0 || base == null || base.signum() <= 0) return;
        BigDecimal maxPercent = posContextService.maxDiscountPercent();
        BigDecimal usedPercent = discount.multiply(BigDecimal.valueOf(100)).divide(base, 2, java.math.RoundingMode.HALF_UP);
        boolean privileged = context.permissions().contains(POSContextService.PRICE_CHANGE_APPROVE);
        if (usedPercent.compareTo(maxPercent) > 0 && !privileged) {
            throw new BusinessRuleViolationException("DISCOUNT_NOT_AUTHORIZED",
                    label + " of " + usedPercent + "% exceeds the authorized limit of " + maxPercent + "%.");
        }
    }

    /** Validates and normalizes payment method; POS supports CASH, BANK, CHAPA. */
    private static String normalizePaymentMethod(String paymentMethod) {
        String normalized = paymentMethod == null || paymentMethod.isBlank()
                ? "CASH" : paymentMethod.trim().toUpperCase();
        if (normalized.equals("BANK_TRANSFER")) normalized = "BANK";
        if (!java.util.Set.of("CASH", "BANK", "CHAPA", "MOBILE_MONEY", "CREDIT").contains(normalized)) {
            throw new IllegalArgumentException(
                    "Unsupported payment method: " + paymentMethod
                            + ". Supported: CASH, BANK, CHAPA.");
        }
        return normalized;
    }

    /**
     * A person's name for display, falling back to their username.
     *
     * <p>{@code User.getFullName()} concatenates unconditionally, so a user with
     * no first or last name yields the literal string "null null" — which would
     * then be rendered in a sales report as though it were a name. Falls back
     * through first+last, then either one, then the username, so a row always
     * identifies a person.
     */
    private String organizationName(String tenantId) {
        if (tenantId == null) return null;
        return organizationRepository.findById(tenantId).map(o -> o.getName()).orElse(null);
    }

    private String displayName(User user) {
        if (user == null) {
            return null;
        }
        String first = user.getFirstName() == null ? "" : user.getFirstName().trim();
        String last = user.getLastName() == null ? "" : user.getLastName().trim();
        String full = (first + " " + last).trim();
        if (!full.isEmpty() && !full.equals("null")) {
            return full;
        }
        return user.getUsername();
    }

    public SaleOrderDTO toDTO(SaleOrder o) {
        SaleOrderDTO dto = new SaleOrderDTO();
        dto.setId(o.getId());
        dto.setOrderNumber(o.getOrderNumber());
        dto.setReference(o.getOrderNumber());   // frontend alias
        dto.setCustomerName(o.getCustomerName());
        dto.setTotalAmount(o.getTotalAmount());
        dto.setDiscount(o.getDiscount() != null ? o.getDiscount() : BigDecimal.ZERO);
        dto.setFinalAmount(o.getFinalAmount());
        dto.setTotal(o.getFinalAmount());        // frontend alias
        dto.setStatus(o.getStatus());
        dto.setPaymentMethod(o.getPaymentMethod());
        dto.setCreatedAt(o.getCreatedAt());
        dto.setVoidStatus(o.getVoidStatus());
        dto.setVoidReason(o.getVoidReason());
        dto.setVoidReviewNote(o.getVoidReviewNote());
        dto.setRefundStatus(o.getRefundStatus());
        dto.setRefundReason(o.getRefundReason());
        dto.setRefundReviewNote(o.getRefundReviewNote());
        dto.setTax(o.getTax() != null ? o.getTax() : BigDecimal.ZERO);
        if (o.getCustomer() != null) {
            dto.setCustomerId(o.getCustomer().getId());
        }
        if (o.getWarehouse() != null) {
            dto.setWarehouseId(o.getWarehouse().getId());
            dto.setWarehouseName(o.getWarehouse().getName());
        }
        dto.setBranchName(o.getBranchName());
        if (o.getBranch() != null) {
            dto.setBranchId(o.getBranch().getId());
            if (o.getBranchName() == null) { dto.setBranchName(o.getBranch().getName()); }
            dto.setBranch(new RefDTO(null, o.getBranchName() != null ? o.getBranchName() : o.getBranch().getName()));
        }
        dto.setOrganizationId(o.getTenantId());
        dto.setOrganizationName(organizationName(o.getTenantId()));
        dto.setTransactionDate(o.getTransactionDate());
        dto.setAmountReceived(o.getAmountReceived());
        dto.setChangeAmount(o.getChangeAmount());
        dto.setAmountPaid(o.getAmountPaid() != null ? o.getAmountPaid() : BigDecimal.ZERO);
        dto.setSubtotal(o.getTotalAmount());
        dto.setWalkIn(o.getWalkIn() != null && o.getWalkIn());
        dto.setCurrency(o.getCurrency() != null ? o.getCurrency() : "ETB");
        if (o.getCreatedBy() != null) {
            dto.setCreatedBy(o.getCreatedBy().getUsername());
            // Cashier and branch travel together because branch is an attribute
            // of the user, not of the order: whoever rang it up is where it was
            // rung. Sending the name with the order keeps the list screen from
            // having to resolve either one per row.
            dto.setCashier(new RefDTO(o.getCreatedBy().getId(),
                    displayName(o.getCreatedBy())));
            // Branch reported is the branch PERSISTED on the sale, not the
            // cashier's current assignment (historical accuracy).
        }
        // derive date string for frontend
        if (o.getCreatedAt() != null) {
            dto.setDate(o.getCreatedAt().format(DATE_FMT));
        }
        // derive payment status — trust the stored field, fall back to status
        if (o.getPaymentStatus() != null && !o.getPaymentStatus().isBlank()) {
            dto.setPaymentStatus(o.getPaymentStatus());
        } else {
            dto.setPaymentStatus(derivePaymentStatus(o));
        }
        // Amount actually received, from the stored running total. Reporting the
        // invoice total as "paid" for every sale would make every credit sale
        // look collected.
        dto.setPaid(o.getAmountPaid() != null ? o.getAmountPaid() : BigDecimal.ZERO);
        dto.setCostOfGoodsSold(o.getCostOfGoodsSold() != null
                ? o.getCostOfGoodsSold() : BigDecimal.ZERO);

        // Map items
        if (o.getItems() != null) {
            dto.setItems(o.getItems().stream().map(i -> {
                SaleOrderItemDTO idto = new SaleOrderItemDTO();
                idto.setId(i.getId());
                if (i.getProduct() != null) {
                    idto.setProductId(i.getProduct().getId());
                    idto.setProductName(i.getProduct().getName());
                    idto.setProductSku(i.getProduct().getSku());
                }
                idto.setQuantity(i.getQuantity());
                idto.setUnitPrice(i.getUnitPrice());
                idto.setSubtotal(i.getSubtotal());
                idto.setTotal(i.getSubtotal());    // frontend alias
                idto.setDiscount(i.getDiscount() != null ? i.getDiscount() : BigDecimal.ZERO);
                idto.setUnitCost(i.getUnitCost());
                return idto;
            }).collect(Collectors.toList()));
        }

        return dto;
    }

    private String derivePaymentStatus(SaleOrder o) {
        if ("PAID".equals(o.getStatus())) return "PAID";
        if ("CANCELLED".equals(o.getStatus())) return "UNPAID";
        return "UNPAID";
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
