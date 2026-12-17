package com.inventory.backend.service;

import com.inventory.backend.dto.*;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final SupplierRepository supplierRepository;
    private final AuditLogService auditLogService;
    private final StockMovementRepository stockMovementRepository;
    private final StockLedgerService ledger;
    private final WarehouseStockService warehouseStockService;
    private final ApprovalService approvalService;
    private final ObjectProvider<AccountingService> accountingServiceProvider;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** Re-exported for callers that already referenced them here. */
    public static final String STATUS_DRAFT = PurchaseOrder.STATUS_DRAFT;
    public static final String STATUS_RECEIVED = PurchaseOrder.STATUS_RECEIVED;

    /**
     * The only states goods may be received from. {@code ORDERED} is the
     * approved state; {@code PARTIALLY_RECEIVED} is approved with some goods
     * already delivered. Every other state (draft, cancelled, returned,
     * received, or any future state such as a rejection) is refused by
     * {@link #requireReceivable}.
     */
    private static final java.util.Set<String> RECEIVABLE_STATUSES = java.util.Set.of(
            PurchaseOrder.STATUS_ORDERED, PurchaseOrder.STATUS_PARTIALLY_RECEIVED);

    @Transactional(readOnly = true)
    public Page<PurchaseOrderDTO> listPurchases(Pageable pageable) {
        String branchId = BranchContext.getCurrentBranchId();
        List<PurchaseOrder> orders = purchaseOrderRepository.findAllWithDetailsInBranch(branchId, pageable);
        List<PurchaseOrderDTO> dtos = orders.stream().map(this::toDTO).collect(Collectors.toList());
        long total = purchaseOrderRepository.countInBranch(branchId);
        return new PageImpl<>(dtos, pageable, total);
    }

    /**
     * Raises a purchase order.
     *
     * <p>Raising an order does not move stock. Goods appear only through
     * {@link #receivePurchase}, which requires {@code PURCHASE_APPROVE} — so the
     * person who asks for goods is not the person who makes them appear, and an
     * order cannot inflate stock by being raised.
     *
     * <p>The previous behaviour received the goods inside this method whenever
     * the caller held the approve permission, which meant "create" and "receive"
     * were one action with two names.
     */
    @Transactional
    public PurchaseOrderDTO createPurchase(CreatePurchaseOrderRequest req) {
        if (req.getItems() == null || req.getItems().isEmpty()) {
            throw new IllegalArgumentException("A purchase order must contain at least one item.");
        }
        User actor = currentUser();

        PurchaseOrder order = new PurchaseOrder();
        order.setSupplierName(req.getSupplierName());
        if (req.getSupplierId() != null) {
            Supplier supplier = supplierRepository.findById(req.getSupplierId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Supplier not found: id=" + req.getSupplierId()));
            order.setSupplier(supplier);
            order.setSupplierName(supplier.getCompanyName());
        }
        // Derived from the saved id, like sale numbers. The previous
        // "PO-" + currentTimeMillis() had no uniqueness retry against a unique
        // column, so two orders created in the same millisecond collided.
        order.setOrderNumber("PO-TMP-" + java.util.UUID.randomUUID());
        order.setCreatedBy(actor);
        order.setTransactionDate(LocalDateTime.now());

        // Resolve from the authenticated branch. An explicit warehouse is only
        // accepted when it belongs to that branch; omitted values use its
        // configured default warehouse.
        Warehouse warehouse = warehouseStockService.resolveDefaultWarehouse(req.getWarehouseId());
        order.setWarehouse(warehouse);
        order.setBranch(warehouse.getBranch());

        boolean autoApprove = hasAuthority("PURCHASE_APPROVE")
                && hasAuthority("ROLE_" + com.inventory.backend.security.RolePermissionCatalog.SUPER_ADMIN)
                && !approvalService.isStrictMakerCheckerEnabled();
        order.setStatus(autoApprove
                ? PurchaseOrder.STATUS_ORDERED : PurchaseOrder.STATUS_DRAFT);

        BigDecimal total = BigDecimal.ZERO;
        List<PurchaseOrderItem> items = new ArrayList<>();

        for (CreatePurchaseOrderItem i : req.getItems()) {
            if (i.getQuantity() == null || i.getQuantity() <= 0) {
                throw new IllegalArgumentException("Purchase quantity must be at least 1.");
            }
            if (i.getUnitCost() == null || i.getUnitCost().signum() < 0) {
                throw new IllegalArgumentException("A non-negative unit cost is required for each purchase line.");
            }
            Product p = productRepository.findById(i.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("Product not found: id=" + i.getProductId()));

            PurchaseOrderItem item = new PurchaseOrderItem();
            item.setPurchaseOrder(order);
            item.setProduct(p);
            item.setQuantity(i.getQuantity());
            // Nothing has arrived yet. Writing the ordered quantity here would
            // make the order look complete the moment it was raised.
            item.setQuantityReceived(0);
            item.setQuantityReturned(0);
            item.setUnitCost(i.getUnitCost());
            item.setSubtotal(i.getUnitCost().multiply(BigDecimal.valueOf(i.getQuantity())));
            items.add(item);

            total = total.add(item.getSubtotal());
        }

        order.setTotalAmount(total);
        order.setItems(items);
        order.setPaymentTerms(req.getPaymentTerms());
        order.setExpectedDeliveryDate(req.getExpectedDeliveryDate());
        if (req.getTax() != null) {
            order.setTax(req.getTax());
            total = total.add(req.getTax());
            order.setTotalAmount(total);
        }
        if (req.getDueDate() != null) {
            order.setDueDate(req.getDueDate());
        } else if (req.getPaymentTerms() != null) {
            order.setDueDate(deriveDueDate(order.getTransactionDate(), req.getPaymentTerms()));
        }

        String requestedPaymentStatus = req.getPaymentStatus() == null || req.getPaymentStatus().isBlank()
                ? "UNPAID" : req.getPaymentStatus().toUpperCase();
        order.setPaymentStatus(requestedPaymentStatus);
        order.setAmountPaid(resolveOpeningPayment(req, total, requestedPaymentStatus));

        PurchaseOrder saved = purchaseOrderRepository.save(order);
        saved.setOrderNumber(String.format("PO-%06d", saved.getId()));
        saved = purchaseOrderRepository.save(saved);

        if (autoApprove) {
            saved.setApprovedBy(actor);
            saved.setApprovedAt(LocalDateTime.now());
            saved = purchaseOrderRepository.save(saved);
        } else {
            approvalService.recordSubmission("PURCHASE_ORDER", String.valueOf(saved.getId()),
                    saved.getOrderNumber(), saved.getTotalAmount(), saved.getBranch(), actor,
                    "Purchase order raised awaiting approval");
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PURCHASE_RAISED", "PURCHASE", String.valueOf(saved.getId()),
                String.format("Raised %s with %s for %s (status %s)",
                        saved.getOrderNumber(), saved.getSupplierName(),
                        total.toPlainString(), saved.getStatus()));

        return toDTO(saved);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderDTO getPurchase(Long id) {
        PurchaseOrder order = findPurchaseInSelectedBranch(id)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Purchase not found: id=" + id));
        return toDTO(order);
    }

    /** Approves a DRAFT or PENDING_APPROVAL purchase order so it becomes ORDERED and ready for receiving. */
    @Transactional
    public PurchaseOrderDTO approvePurchase(Long id, String note) {
        requireAnyAuthority("PURCHASE_APPROVE");
        PurchaseOrder order = findPurchaseInSelectedBranchForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Purchase not found: id=" + id));
        String status = order.getStatus();
        if (!PurchaseOrder.STATUS_DRAFT.equals(status)
                && !PurchaseOrder.STATUS_PENDING_APPROVAL.equals(status)) {
            throw new IllegalArgumentException(
                    "Only a DRAFT or PENDING_APPROVAL purchase order can be approved; current status: " + status);
        }
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getCreatedBy(), actor, "PURCHASE_ORDER");
        order.setStatus(PurchaseOrder.STATUS_ORDERED);
        order.setApprovedBy(actor);
        order.setApprovedAt(LocalDateTime.now());
        order.setReviewNote(note);
        PurchaseOrder saved = purchaseOrderRepository.save(order);
        approvalService.recordDecision("PURCHASE_ORDER", String.valueOf(saved.getId()), true, actor, note);
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PURCHASE_APPROVED", "PURCHASE", String.valueOf(saved.getId()),
                saved.getOrderNumber() + (note == null || note.isBlank() ? "" : " — " + note));
        return toDTO(saved);
    }

    /** Rejects a DRAFT or PENDING_APPROVAL purchase order so it cannot be approved or received. */
    @Transactional
    public PurchaseOrderDTO rejectPurchase(Long id, String reason) {
        requireAnyAuthority("PURCHASE_APPROVE");
        PurchaseOrder order = findPurchaseInSelectedBranchForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Purchase not found: id=" + id));
        String status = order.getStatus();
        if (!PurchaseOrder.STATUS_DRAFT.equals(status)
                && !PurchaseOrder.STATUS_PENDING_APPROVAL.equals(status)) {
            throw new IllegalArgumentException(
                    "Only a DRAFT or PENDING_APPROVAL purchase order can be rejected; current status: " + status);
        }
        User actor = currentUser();
        approvalService.enforceMakerChecker(order.getCreatedBy(), actor, "PURCHASE_ORDER");
        order.setStatus(PurchaseOrder.STATUS_REJECTED);
        order.setRejectedBy(actor);
        order.setRejectedAt(LocalDateTime.now());
        if (reason != null && !reason.isBlank()) {
            order.setReviewNote(reason);
        }
        PurchaseOrder saved = purchaseOrderRepository.save(order);
        approvalService.recordDecision("PURCHASE_ORDER", String.valueOf(saved.getId()), false, actor, reason);
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PURCHASE_REJECTED", "PURCHASE", String.valueOf(saved.getId()),
                saved.getOrderNumber() + (reason == null || reason.isBlank() ? "" : " — " + reason));
        return toDTO(saved);
    }

    /**
     * Receives an approved purchase order in full: adds remaining ordered stock
     * and marks it RECEIVED.
     */
    @Transactional
    public PurchaseOrderDTO receivePurchase(Long id) {
        return receivePurchase(id, null);
    }

    @Transactional
    public PurchaseOrderDTO receivePurchase(Long id, String idempotencyKey) {
        return applyReceipt(id, null, true, idempotencyKey);
    }

    /**
     * Records part of an approved order as delivered, leaving the rest outstanding.
     */
    @Transactional
    public PurchaseOrderDTO receivePartial(Long id, Map<Long, Integer> quantitiesByLineId) {
        return receivePartial(id, quantitiesByLineId, null);
    }

    @Transactional
    public PurchaseOrderDTO receivePartial(Long id, Map<Long, Integer> quantitiesByLineId, String idempotencyKey) {
        return applyReceipt(id, quantitiesByLineId, false, idempotencyKey);
    }

    /**
     * Centralized, transaction-safe receiving pipeline shared by both full and
     * partial receiving so state, approval, quantity, and idempotency rules can
     * never diverge.
     */
    private PurchaseOrderDTO applyReceipt(Long id, Map<Long, Integer> quantitiesByLineId,
                                          boolean fullReceipt, String idempotencyKey) {
        requireAnyAuthority("PURCHASE_APPROVE", "INVENTORY_RECEIVE");

        PurchaseOrder order = findPurchaseInSelectedBranchForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Purchase not found: id=" + id));

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            String idemGroup = receiptMovementGroup(order.getId(), idempotencyKey);
            if (stockMovementRepository.countByMovementGroup(idemGroup) > 0) {
                return toDTO(order);
            }
        }

        User actor = currentUser();
        validateReceivableOrder(order);

        Map<Long, PurchaseOrderItem> itemsById = new LinkedHashMap<>();
        for (PurchaseOrderItem item : order.getItems()) {
            itemsById.put(item.getId(), item);
        }

        Map<Long, Integer> receivePlan = new LinkedHashMap<>();
        if (fullReceipt) {
            for (PurchaseOrderItem item : order.getItems()) {
                int outstanding = item.getQuantityOutstanding();
                if (outstanding <= 0) {
                    throw new IllegalArgumentException(String.format(
                            "Line '%s' on %s has already been received in full. "
                                    + "Receiving it again would add the same stock twice.",
                            item.getProduct() != null ? item.getProduct().getName() : "?",
                            order.getOrderNumber()));
                }
                receivePlan.put(item.getId(), outstanding);
            }
        } else {
            if (quantitiesByLineId == null || quantitiesByLineId.isEmpty()) {
                throw new IllegalArgumentException("Supply at least one line and a quantity to receive.");
            }
            for (Map.Entry<Long, Integer> entry : quantitiesByLineId.entrySet()) {
                Long lineId = entry.getKey();
                Integer requested = entry.getValue();
                PurchaseOrderItem item = lineId == null ? null : itemsById.get(lineId);
                if (item == null) {
                    throw new IllegalArgumentException(
                            "Line " + lineId + " does not belong to purchase " + order.getOrderNumber() + ".");
                }
                if (requested == null || requested <= 0) {
                    throw new IllegalArgumentException("A receipt quantity must be a positive number.");
                }
                int outstanding = item.getQuantityOutstanding();
                if (requested > outstanding) {
                    throw new IllegalArgumentException(String.format(
                            "Cannot receive %d of '%s': only %d of the %d ordered are still outstanding.",
                            requested, item.getProduct() != null ? item.getProduct().getName() : "?",
                            outstanding, item.getQuantity()));
                }
                receivePlan.put(lineId, requested);
            }
        }

        Warehouse warehouse = order.getWarehouse() != null
                ? order.getWarehouse()
                : warehouseStockService.resolveDefaultWarehouse(null);

        String group = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? receiptMovementGroup(order.getId(), idempotencyKey)
                : StockLedgerService.newGroup("PO-" + order.getId());
        boolean firstReceiptOnOrder = !PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equals(order.getStatus());

        // Sort deterministically by product ID so concurrent receipts never deadlock on warehouse_stock.
        List<PurchaseOrderItem> orderedLines = order.getItems().stream()
                .filter(item -> receivePlan.containsKey(item.getId()))
                .sorted(Comparator.comparing(item -> item.getProduct() != null ? item.getProduct().getId() : 0L))
                .toList();

        BigDecimal receivedValue = BigDecimal.ZERO;
        for (PurchaseOrderItem item : orderedLines) {
            int qtyToReceive = receivePlan.get(item.getId());
            String reason = fullReceipt ? "Goods received from supplier" : "Part delivery from supplier";
            String note = fullReceipt
                    ? "Purchase received: " + order.getOrderNumber() + " — " + qtyToReceive + " of " + item.getQuantity() + " ordered"
                    : "Partial receipt: " + order.getOrderNumber() + " — " + qtyToReceive + " of " + item.getQuantity() + " ordered";

            ledger.post(StockMovement.TYPE_PURCHASE_RECEIPT, item.getProduct().getId(),
                    warehouse.getId(), qtyToReceive, order.getOrderNumber(),
                    reason, note, item.getUnitCost(), group, StockMovement.Status.APPROVED, actor);

            item.setQuantityReceived(item.getEffectiveReceived() + qtyToReceive);
            receivedValue = receivedValue.add(
                    nz(item.getUnitCost()).multiply(BigDecimal.valueOf(qtyToReceive)));

            if (item.getProduct() != null) {
                item.getProduct().setPurchasePrice(item.getUnitCost());
                productRepository.save(item.getProduct());
            }
        }

        boolean fullyReceived = order.getItems().stream().allMatch(PurchaseOrderItem::isFullyReceived);
        order.setStatus(fullyReceived
                ? PurchaseOrder.STATUS_RECEIVED : PurchaseOrder.STATUS_PARTIALLY_RECEIVED);
        // Receiving records the receiving actor/timestamp without overwriting approval metadata.
        order.setReceivedBy(actor);
        order.setReceivedAt(LocalDateTime.now());
        PurchaseOrder saved = purchaseOrderRepository.save(order);

        if (receivedValue.signum() > 0) {
            BigDecimal totalOrderCost = nz(saved.getTotalAmount());
            BigDecimal totalTax = nz(saved.getTax());
            BigDecimal netOrderCost = totalOrderCost.subtract(totalTax).max(BigDecimal.ZERO);
            BigDecimal ratio = netOrderCost.signum() > 0
                    ? receivedValue.divide(netOrderCost, 6, java.math.RoundingMode.HALF_UP).min(BigDecimal.ONE)
                    : (fullReceipt ? BigDecimal.ONE : BigDecimal.ZERO);
            BigDecimal receiptTax = totalTax.multiply(ratio).setScale(2, java.math.RoundingMode.HALF_UP);
            BigDecimal receiptGross = receivedValue.add(receiptTax);
            BigDecimal paidApplied = (fullReceipt && firstReceiptOnOrder)
                    ? nz(saved.getAmountPaid()).min(receiptGross)
                    : BigDecimal.ZERO;
            BigDecimal unpaidAdded = receiptGross.subtract(paidApplied).max(BigDecimal.ZERO);
            if (saved.getSupplier() != null && unpaidAdded.signum() > 0) {
                Supplier sup = saved.getSupplier();
                sup.setOutstandingBalance(nz(sup.getOutstandingBalance()).add(unpaidAdded));
                supplierRepository.save(sup);
            }
            AccountingService acc = accountingServiceProvider != null ? accountingServiceProvider.getIfAvailable() : null;
            if (acc != null) {
                String sourceKey = (fullReceipt && firstReceiptOnOrder && (idempotencyKey == null || idempotencyKey.isBlank()))
                        ? String.valueOf(saved.getId())
                        : saved.getId() + "-" + group;
                acc.postPurchaseReceiptJournal(saved, receivedValue, receiptTax, paidApplied, sourceKey, actor);
            }
        }

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                fullyReceived ? "PURCHASE_RECEIVED" : "PURCHASE_PARTIALLY_RECEIVED",
                "PURCHASE", String.valueOf(saved.getId()),
                String.format("%s %s into %s (value %s)",
                        fullyReceived ? "Received" : "Partially received",
                        saved.getOrderNumber(), warehouse.getName(), receivedValue.toPlainString()));
        return toDTO(saved);
    }

    /**
     * Authoritative purchase-order state & approval guard shared by full and partial receiving.
     */
    private void validateReceivableOrder(PurchaseOrder order) {
        String status = order.getStatus();
        if (PurchaseOrder.STATUS_CANCELLED.equals(status)) {
            throw new IllegalArgumentException("A cancelled purchase order cannot be received.");
        }
        if (PurchaseOrder.STATUS_REJECTED.equals(status)) {
            throw new IllegalArgumentException("A rejected purchase order cannot be received.");
        }
        if (PurchaseOrder.STATUS_RETURNED.equals(status)) {
            throw new IllegalArgumentException("A returned purchase order cannot be received.");
        }
        if (PurchaseOrder.STATUS_RECEIVED.equals(status)) {
            throw new IllegalArgumentException("This purchase order has already been received in full.");
        }
        if (PurchaseOrder.STATUS_DRAFT.equals(status) || PurchaseOrder.STATUS_PENDING_APPROVAL.equals(status)) {
            throw new IllegalArgumentException(
                    "Purchase order must be approved before receiving goods (current status: " + status + ").");
        }
        if (!PurchaseOrder.STATUS_ORDERED.equals(status)
                && !PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equals(status)) {
            throw new IllegalArgumentException(
                    "Purchase order cannot be received in status: " + status + ".");
        }
        if (approvalService.hasUnapprovedRequest("PURCHASE_ORDER", String.valueOf(order.getId()))) {
            throw new IllegalArgumentException(
                    "Purchase order has an unresolved or rejected approval request and cannot be received.");
        }
        if (order.getCreatedBy() != null && order.getApprovedBy() != null) {
            approvalService.enforceMakerChecker(order.getCreatedBy(), order.getApprovedBy(), "PURCHASE_ORDER");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new IllegalArgumentException("This purchase order has no lines to receive.");
        }
    }

    /**
     * Marks an order cancelled.
     *
     * <p>Refused once goods have arrived: cancelling a received order would
     * leave stock with no document explaining where it came from. The correct
     * instrument for goods that arrived in error is a purchase return.
     */
    @Transactional
    public PurchaseOrderDTO cancel(Long id, String reason) {
        requireAnyAuthority("PURCHASE_CANCEL");
        PurchaseOrder order = findPurchaseInSelectedBranchForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Purchase not found: id=" + id));
        String status = order.getStatus();
        if (PurchaseOrder.STATUS_RECEIVED.equals(status)
                || PurchaseOrder.STATUS_PARTIALLY_RECEIVED.equals(status)) {
            throw new IllegalArgumentException(
                    "This order has goods received against it. Record a purchase return instead of cancelling it.");
        }
        if (PurchaseOrder.STATUS_CANCELLED.equals(status)) {
            throw new IllegalArgumentException("This purchase order is already cancelled.");
        }
        if (PurchaseOrder.STATUS_REJECTED.equals(status) || PurchaseOrder.STATUS_RETURNED.equals(status)) {
            throw new IllegalArgumentException("A " + status.toLowerCase() + " purchase order cannot be cancelled.");
        }
        User actor = currentUser();
        order.setStatus(PurchaseOrder.STATUS_CANCELLED);
        order.setCancelledBy(actor);
        order.setCancelledAt(LocalDateTime.now());
        if (reason != null && !reason.isBlank()) {
            order.setReviewNote(reason);
        }
        PurchaseOrder saved = purchaseOrderRepository.save(order);
        approvalService.recordDecision("PURCHASE_ORDER", String.valueOf(saved.getId()), false, actor, reason);
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "PURCHASE_CANCELLED", "PURCHASE", String.valueOf(saved.getId()),
                saved.getOrderNumber() + (reason == null ? "" : " — " + reason));
        return toDTO(saved);
    }

    /** Orders with goods still outstanding, oldest first. */
    @Transactional(readOnly = true)
    public Page<PurchaseOrderDTO> listOutstanding(Pageable pageable) {
        return purchaseOrderRepository.findNotFullyReceivedInBranch(
                BranchContext.getCurrentBranchId(), pageable).map(this::toDTO);
    }

    private java.util.Optional<PurchaseOrder> findPurchaseInSelectedBranch(Long id) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null ? purchaseOrderRepository.findById(id)
                : purchaseOrderRepository.findByIdAndWarehouse_Branch_Id(id, branchId);
    }

    private java.util.Optional<PurchaseOrder> findPurchaseInSelectedBranchForUpdate(Long id) {
        String branchId = BranchContext.getCurrentBranchId();
        return branchId == null ? purchaseOrderRepository.findByIdForUpdate(id)
                : purchaseOrderRepository.findByIdAndWarehouse_Branch_IdForUpdate(id, branchId);
    }

    private void requireAnyAuthority(String... authorities) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null) {
            return;
        }
        for (String authority : authorities) {
            if (authentication.getAuthorities().stream()
                    .anyMatch(a -> authority.equals(a.getAuthority()))) {
                return;
            }
        }
        throw new AccessDeniedException("You do not have permission to perform this purchase operation.");
    }

    private static String receiptMovementGroup(Long purchaseOrderId, String idempotencyKey) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(idempotencyKey.trim().getBytes(StandardCharsets.UTF_8));
            String hex = HexFormat.of().formatHex(digest).substring(0, 24);
            return "PO-" + purchaseOrderId + "-IDEM-" + hex;
        } catch (Exception e) {
            return "PO-" + purchaseOrderId + "-IDEM-" + Integer.toHexString(idempotencyKey.trim().hashCode());
        }
    }

    /**
     * Days of credit taken from a "NET 30"-style term.
     */
    static LocalDate deriveDueDate(LocalDateTime transactionDate, String paymentTerms) {
        if (paymentTerms == null) {
            return null;
        }
        String digits = paymentTerms.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return null;
        }
        LocalDate start = transactionDate != null
                ? transactionDate.toLocalDate() : LocalDate.now();
        return start.plusDays(Integer.parseInt(digits));
    }

    private boolean hasAuthority(String authority) {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private User currentUser() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder
                .getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        String principal = authentication.getName();
        return userRepository.findByEmail(principal)
                .or(() -> userRepository.findByUsername(principal))
                .orElse(null);
    }

    public PurchaseOrderDTO toDTO(PurchaseOrder o) {
        PurchaseOrderDTO dto = new PurchaseOrderDTO();
        dto.setId(o.getId());
        dto.setOrderNumber(o.getOrderNumber());
        dto.setReference(o.getOrderNumber());   // frontend alias
        dto.setSupplierName(o.getSupplierName());
        dto.setSupplierId(o.getSupplier() != null ? o.getSupplier().getId() : null);
        dto.setWarehouseId(o.getWarehouse() != null ? o.getWarehouse().getId() : null);
        dto.setWarehouseName(o.getWarehouse() != null ? o.getWarehouse().getName() : null);
        dto.setTotalAmount(o.getTotalAmount());
        dto.setTotal(o.getTotalAmount());        // frontend alias
        dto.setStatus(o.getStatus());
        dto.setCreatedAt(o.getCreatedAt());
        dto.setApprovedAt(o.getApprovedAt());
        dto.setApprovedByName(o.getApprovedBy() != null ? o.getApprovedBy().getUsername() : null);
        dto.setReceivedAt(o.getReceivedAt());
        dto.setReceivedByName(o.getReceivedBy() != null ? o.getReceivedBy().getUsername() : null);
        dto.setReviewNote(o.getReviewNote());
        dto.setPaymentTerms(o.getPaymentTerms());
        dto.setDueDate(o.getDueDate());
        dto.setExpectedDeliveryDate(o.getExpectedDeliveryDate());
        dto.setBalanceDue(o.getBalanceDue());

        if (o.getCreatedAt() != null) {
            dto.setDate(o.getCreatedAt().format(DATE_FMT));
        }

        // Use the stored payment status. A purchase can be RECEIVED (goods
        // have arrived) but UNPAID (bought on credit), so we must not infer
        // the payment status from the order status.
        //
        // Fall back to legacy logic only for rows that predate the column:
        // those have a null paymentStatus.
        String storedPaymentStatus = o.getPaymentStatus();
        if (storedPaymentStatus != null && !storedPaymentStatus.isBlank()) {
            dto.setPaymentStatus(storedPaymentStatus.toLowerCase());
            BigDecimal paid = o.getAmountPaid() != null ? o.getAmountPaid() : BigDecimal.ZERO;
            dto.setPaid(paid);
            dto.setAmountPaid(paid);
        } else if ("RECEIVED".equals(o.getStatus())) {
            // Legacy row: RECEIVED → assume it was paid at the time.
            dto.setPaymentStatus("paid");
            dto.setPaid(o.getTotalAmount());
            dto.setAmountPaid(o.getTotalAmount());
        } else {
            dto.setPaymentStatus("unpaid");
            dto.setPaid(BigDecimal.ZERO);
            dto.setAmountPaid(BigDecimal.ZERO);
        }

        if (o.getItems() != null) {
            dto.setItems(o.getItems().stream().map(i -> {
                PurchaseOrderItemDTO idto = new PurchaseOrderItemDTO();
                idto.setId(i.getId());
                if (i.getProduct() != null) {
                    idto.setProductId(i.getProduct().getId());
                    idto.setProductName(i.getProduct().getName());
                    idto.setProductSku(i.getProduct().getSku());
                }
                idto.setQuantity(i.getQuantity());
                idto.setQuantityReceived(i.getEffectiveReceived());
                idto.setQuantityOutstanding(i.getQuantityOutstanding());
                idto.setUnitCost(i.getUnitCost());
                idto.setSubtotal(i.getSubtotal());
                idto.setTotal(i.getSubtotal());
                return idto;
            }).collect(Collectors.toList()));
        }

        return dto;
    }

    private static BigDecimal resolveOpeningPayment(CreatePurchaseOrderRequest req,
                                                     BigDecimal total,
                                                     String paymentStatus) {
        if ("PAID".equals(paymentStatus)) {
            return total;
        }
        if ("PARTIAL".equals(paymentStatus) && req.getAmountPaid() != null) {
            BigDecimal paid = req.getAmountPaid();
            return paid.compareTo(total) > 0 ? total : paid;
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
