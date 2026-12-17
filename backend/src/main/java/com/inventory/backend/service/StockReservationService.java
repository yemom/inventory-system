package com.inventory.backend.service;

import com.inventory.backend.chapa.ChapaProperties;
import com.inventory.backend.exception.BusinessRuleViolationException;
import com.inventory.backend.model.Branch;
import com.inventory.backend.model.Product;
import com.inventory.backend.model.SaleOrder;
import com.inventory.backend.model.SaleOrderItem;
import com.inventory.backend.model.StockMovement;
import com.inventory.backend.model.StockReservation;
import com.inventory.backend.model.User;
import com.inventory.backend.model.Warehouse;
import com.inventory.backend.model.WarehouseStock;
import com.inventory.backend.repository.ProductRepository;
import com.inventory.backend.repository.StockMovementRepository;
import com.inventory.backend.repository.StockReservationRepository;
import com.inventory.backend.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Owns the lifecycle of temporary stock reservations for pending Chapa sales.
 *
 * <p>Locking hierarchy (strictly ascending to prevent deadlocks):
 * {@code SaleOrder -> ChapaTransaction -> StockReservation -> Product -> WarehouseStock}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StockReservationService {

    public enum ConsumptionOutcome {
        CONSUMED,
        ALREADY_CONSUMED,
        RE_RESERVED_AND_CONSUMED,
        STOCK_UNAVAILABLE,
        NO_RESERVATIONS
    }

    private final StockReservationRepository stockReservationRepository;
    private final ProductRepository productRepository;
    private final WarehouseStockService warehouseStockService;
    private final StockLedgerService stockLedgerService;
    private final StockMovementRepository stockMovementRepository;
    private final AuditLogService auditLogService;
    private final ChapaProperties chapaProperties;

    public LocalDateTime computeExpirationTimestamp() {
        int minutes = Math.max(1, chapaProperties.getStockReservationMinutes());
        return LocalDateTime.now().plusMinutes(minutes);
    }

    /**
     * Atomically reserves stock for every item of a pending Chapa sale without
     * deducting physical on-hand inventory.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<StockReservation> reserveForSale(SaleOrder order, Warehouse warehouse, Branch branch, User actor) {
        if (order == null || order.getId() == null) {
            throw new IllegalArgumentException("SaleOrder must be persisted before reserving stock.");
        }
        if (warehouse == null || warehouse.getId() == null) {
            throw new IllegalArgumentException("Warehouse is required for stock reservation.");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            throw new IllegalArgumentException("Cannot reserve stock for an empty sale order.");
        }

        String tenantId = order.getTenantId() != null && !order.getTenantId().isBlank()
                ? order.getTenantId() : TenantContext.getCurrentTenantId();

        if (warehouse.getTenantId() != null && !tenantId.equals(warehouse.getTenantId())) {
            throw new AccessDeniedException("Warehouse belongs to a different organization.");
        }
        if (!warehouse.isActive() || warehouse.isDeleted()) {
            throw new BusinessRuleViolationException("WAREHOUSE_DISABLED",
                    "Warehouse '" + warehouse.getName() + "' is not active.");
        }

        // Prevent duplicate active reservations for the same sale
        List<StockReservation> existingActive = stockReservationRepository
                .findBySaleOrderIdAndStatusForUpdate(order.getId(), StockReservation.STATUS_ACTIVE);
        if (!existingActive.isEmpty()) {
            return existingActive;
        }

        // Aggregate quantities by product and lock in ascending productId order to prevent deadlocks
        Map<Long, Integer> requestedByProduct = new LinkedHashMap<>();
        for (SaleOrderItem item : order.getItems()) {
            if (item.getProduct() == null || item.getProduct().getId() == null) {
                throw new IllegalArgumentException("Product is required on every sale item.");
            }
            int qty = item.getQuantity() == null ? 0 : item.getQuantity();
            if (qty <= 0) {
                throw new IllegalArgumentException("Reserved quantity must be positive.");
            }
            requestedByProduct.merge(item.getProduct().getId(), qty, Integer::sum);
        }

        List<Long> sortedProductIds = requestedByProduct.keySet().stream().sorted().toList();
        for (Long productId : sortedProductIds) {
            Product product = productRepository.findByIdWithLock(productId)
                    .orElseThrow(() -> new IllegalArgumentException("Product not found: id=" + productId));
            if (product.getTenantId() != null && !tenantId.equals(product.getTenantId())) {
                throw new AccessDeniedException("Product belongs to a different organization.");
            }
            if (!product.isActive()) {
                throw new IllegalArgumentException("Product '" + product.getName() + "' is not active and cannot be reserved.");
            }
            WarehouseStock stock = warehouseStockService.lockStock(productId, warehouse.getId());
            int physical = Math.max(0, stock.getQuantity());
            int alreadyReserved = stockReservationRepository.sumActiveQuantity(productId, warehouse.getId());
            int available = Math.max(0, physical - alreadyReserved);
            int requested = requestedByProduct.get(productId);
            if (available < requested) {
                throw new IllegalArgumentException(String.format(
                        "Insufficient available stock for '%s' in %s. Available: %d, Requested: %d.",
                        product.getName(), warehouse.getName(), available, requested));
            }
        }

        LocalDateTime expiresAt = computeExpirationTimestamp();
        List<StockReservation> created = new ArrayList<>();
        for (SaleOrderItem item : order.getItems()) {
            StockReservation reservation = StockReservation.builder()
                    .branch(branch)
                    .product(item.getProduct())
                    .warehouse(warehouse)
                    .saleOrder(order)
                    .saleOrderItem(item)
                    .quantity(item.getQuantity())
                    .status(StockReservation.STATUS_ACTIVE)
                    .reference(order.getOrderNumber())
                    .createdBy(actor)
                    .expiresAt(expiresAt)
                    .build();
            reservation.setTenantId(tenantId);
            created.add(reservation);
        }
        List<StockReservation> saved = stockReservationRepository.saveAll(created);
        stockReservationRepository.flush();

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "STOCK_RESERVATION_CREATED", "SALE", String.valueOf(order.getId()),
                String.format("Reserved %d line(s) for %s at %s until %s",
                        saved.size(), order.getOrderNumber(), warehouse.getName(), expiresAt));
        return saved;
    }

    /**
     * Re-reserves stock when retrying Chapa initialization after a prior explicit
     * initialization failure released the reservation, provided the sale is still
     * PENDING and stock is available.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean ensureActiveForRetry(SaleOrder order, User actor) {
        if (order == null || order.getId() == null || order.getWarehouse() == null) {
            return false;
        }
        if (!"CHAPA".equalsIgnoreCase(order.getPaymentMethod()) || !"PENDING".equalsIgnoreCase(order.getStatus())) {
            return false;
        }
        List<StockReservation> all = stockReservationRepository.findBySaleOrderIdForUpdate(order.getId());
        if (all.isEmpty()) {
            return false;
        }
        boolean hasActive = all.stream().anyMatch(StockReservation::isActive);
        if (hasActive) {
            LocalDateTime newExpiry = computeExpirationTimestamp();
            for (StockReservation sr : all) {
                if (sr.isActive()) {
                    sr.setExpiresAt(newExpiry);
                }
            }
            stockReservationRepository.saveAll(all);
            return true;
        }
        boolean anyConsumed = all.stream().anyMatch(sr -> StockReservation.STATUS_CONSUMED.equals(sr.getStatus()));
        if (anyConsumed) {
            return false;
        }
        reserveForSale(order, order.getWarehouse(), order.getBranch(), actor);
        return true;
    }

    /**
     * Converts active stock reservations into a permanent inventory deduction
     * inside an already-locked SaleOrder transaction. Handles idempotency and
     * late payments arriving after reservation expiry.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ConsumptionOutcome consumeReservationsForSale(SaleOrder order, User actor, String source) {
        if (order == null || order.getId() == null) {
            return ConsumptionOutcome.NO_RESERVATIONS;
        }
        List<StockReservation> reservations = stockReservationRepository.findBySaleOrderIdForUpdate(order.getId());
        if (reservations.isEmpty()) {
            return ConsumptionOutcome.NO_RESERVATIONS;
        }

        boolean anyActive = reservations.stream().anyMatch(StockReservation::isActive);
        boolean allConsumed = reservations.stream()
                .allMatch(sr -> StockReservation.STATUS_CONSUMED.equals(sr.getStatus()));
        if (allConsumed) {
            return ConsumptionOutcome.ALREADY_CONSUMED;
        }

        if (anyActive) {
            List<StockReservation> active = reservations.stream()
                    .filter(StockReservation::isActive)
                    .sorted(Comparator.comparing((StockReservation sr) -> sr.getProduct().getId())
                            .thenComparing(sr -> sr.getWarehouse().getId())
                            .thenComparing(StockReservation::getId))
                    .toList();

            // Lock products & warehouse stocks in deterministic order
            for (StockReservation sr : active) {
                productRepository.findByIdWithLock(sr.getProduct().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Product not found: id=" + sr.getProduct().getId()));
                warehouseStockService.lockStock(sr.getProduct().getId(), sr.getWarehouse().getId());
            }

            LocalDateTime now = LocalDateTime.now();
            for (StockReservation sr : active) {
                if (!sr.isActive()) {
                    throw new IllegalStateException("Cannot consume non-active reservation id=" + sr.getId());
                }
                sr.setStatus(StockReservation.STATUS_CONSUMED);
                sr.setConsumedAt(now);
                sr.setReleaseSource(source);
            }
            stockReservationRepository.saveAll(active);
            stockReservationRepository.flush();

            postPermanentSaleMovements(order, active, actor);

            auditLogService.log(actor == null ? null : actor.getId(),
                    actor == null ? "system" : actor.getUsername(),
                    "STOCK_RESERVATION_CONSUMED", "SALE", String.valueOf(order.getId()),
                    String.format("Consumed %d reservation(s) for %s via %s",
                            active.size(), order.getOrderNumber(), source));
            return ConsumptionOutcome.CONSUMED;
        }

        // Late payment after expiration/release (Scenario 7E): check if stock can be safely re-reserved
        return attemptLateReReserveAndConsume(order, actor, source);
    }

    private ConsumptionOutcome attemptLateReReserveAndConsume(SaleOrder order, User actor, String source) {
        if (order.getWarehouse() == null || order.getItems() == null || order.getItems().isEmpty()) {
            return ConsumptionOutcome.STOCK_UNAVAILABLE;
        }
        Warehouse warehouse = order.getWarehouse();
        Map<Long, Integer> needed = new LinkedHashMap<>();
        for (SaleOrderItem item : order.getItems()) {
            if (item.getProduct() == null || item.getProduct().getId() == null) {
                return ConsumptionOutcome.STOCK_UNAVAILABLE;
            }
            needed.merge(item.getProduct().getId(), item.getQuantity() == null ? 0 : item.getQuantity(), Integer::sum);
        }

        List<Long> sortedProductIds = needed.keySet().stream().sorted().toList();
        for (Long productId : sortedProductIds) {
            productRepository.findByIdWithLock(productId).orElse(null);
            WarehouseStock stock = warehouseStockService.lockStock(productId, warehouse.getId());
            int physical = Math.max(0, stock.getQuantity());
            int activeReserved = stockReservationRepository.sumActiveQuantity(productId, warehouse.getId());
            int available = Math.max(0, physical - activeReserved);
            if (available < needed.get(productId)) {
                auditLogService.log(actor == null ? null : actor.getId(),
                        actor == null ? "system" : actor.getUsername(),
                        "STOCK_RESERVATION_SHORTFALL_AFTER_EXPIRY", "SALE", String.valueOf(order.getId()),
                        String.format("Late verified payment for %s could not re-reserve product %d (available=%d, needed=%d)",
                                order.getOrderNumber(), productId, available, needed.get(productId)));
                return ConsumptionOutcome.STOCK_UNAVAILABLE;
            }
        }

        LocalDateTime now = LocalDateTime.now();
        List<StockReservation> recoveryRows = new ArrayList<>();
        for (SaleOrderItem item : order.getItems()) {
            StockReservation sr = StockReservation.builder()
                    .branch(order.getBranch())
                    .product(item.getProduct())
                    .warehouse(warehouse)
                    .saleOrder(order)
                    .saleOrderItem(item)
                    .quantity(item.getQuantity())
                    .status(StockReservation.STATUS_CONSUMED)
                    .reference(order.getOrderNumber())
                    .createdBy(actor)
                    .expiresAt(now)
                    .consumedAt(now)
                    .releaseReason("RE_RESERVED_ON_LATE_PAYMENT")
                    .releaseSource(source)
                    .build();
            sr.setTenantId(order.getTenantId());
            recoveryRows.add(sr);
        }
        stockReservationRepository.saveAll(recoveryRows);
        stockReservationRepository.flush();

        postPermanentSaleMovements(order, recoveryRows, actor);

        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                "STOCK_RESERVATION_RE_RESERVED_CONSUMED", "SALE", String.valueOf(order.getId()),
                String.format("Re-reserved and consumed stock for late verified payment on %s via %s",
                        order.getOrderNumber(), source));
        return ConsumptionOutcome.RE_RESERVED_AND_CONSUMED;
    }

    private void postPermanentSaleMovements(SaleOrder order, List<StockReservation> consumed, User actor) {
        String group = "SALE-" + order.getId();
        if (stockMovementRepository.countByMovementGroup(group) > 0) {
            log.warn("Stock movements for sale {} (group={}) already posted; skipping duplicate deduction",
                    order.getOrderNumber(), group);
            return;
        }
        Map<Long, BigDecimal> unitCostByItemId = new LinkedHashMap<>();
        if (order.getItems() != null) {
            for (SaleOrderItem item : order.getItems()) {
                if (item.getId() != null) {
                    unitCostByItemId.put(item.getId(), item.getUnitCost());
                }
            }
        }
        for (StockReservation sr : consumed) {
            BigDecimal unitCost = sr.getSaleOrderItem() != null
                    ? unitCostByItemId.get(sr.getSaleOrderItem().getId())
                    : warehouseStockService.unitCostOf(sr.getProduct().getId(), sr.getWarehouse().getId());
            if (unitCost == null && sr.getProduct() != null) {
                unitCost = sr.getProduct().getPurchasePrice() != null
                        ? sr.getProduct().getPurchasePrice() : BigDecimal.ZERO;
            }
            stockLedgerService.post(
                    StockMovement.TYPE_SALE,
                    sr.getProduct().getId(),
                    sr.getWarehouse().getId(),
                    -sr.getQuantity(),
                    order.getOrderNumber(),
                    "Customer sale (Chapa verified)",
                    "Sale: " + order.getOrderNumber() + " at " + sr.getWarehouse().getName(),
                    unitCost,
                    group,
                    StockMovement.Status.APPROVED,
                    actor);
        }
    }

    /**
     * Releases all ACTIVE reservations for a sale idempotently. Never releases
     * CONSUMED reservations and never releases the same reservation twice.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int releaseReservationsForSale(Long saleOrderId, String targetStatus, String reason, String source, User actor) {
        if (saleOrderId == null) {
            return 0;
        }
        if (!StockReservation.STATUS_RELEASED.equals(targetStatus)
                && !StockReservation.STATUS_EXPIRED.equals(targetStatus)) {
            throw new IllegalArgumentException("Invalid release status: " + targetStatus);
        }
        List<StockReservation> active = stockReservationRepository
                .findBySaleOrderIdAndStatusForUpdate(saleOrderId, StockReservation.STATUS_ACTIVE);
        if (active.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        for (StockReservation sr : active) {
            sr.setStatus(targetStatus);
            sr.setReleasedAt(now);
            sr.setReleaseReason(reason);
            sr.setReleaseSource(source);
        }
        stockReservationRepository.saveAll(active);
        stockReservationRepository.flush();

        String action = StockReservation.STATUS_EXPIRED.equals(targetStatus)
                ? "STOCK_RESERVATION_EXPIRED" : "STOCK_RESERVATION_RELEASED";
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                action, "SALE", String.valueOf(saleOrderId),
                String.format("Released %d active reservation(s) as %s (reason=%s, source=%s)",
                        active.size(), targetStatus, reason, source));
        return active.size();
    }

    @Transactional(readOnly = true)
    public LocalDateTime activeExpirationForSale(Long saleOrderId) {
        return stockReservationRepository
                .findBySaleOrderIdAndStatusOrderByIdAsc(saleOrderId, StockReservation.STATUS_ACTIVE)
                .stream()
                .map(StockReservation::getExpiresAt)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public boolean hasAnyReservation(Long saleOrderId) {
        return !stockReservationRepository.findBySaleOrderIdOrderByIdAsc(saleOrderId).isEmpty();
    }
}
