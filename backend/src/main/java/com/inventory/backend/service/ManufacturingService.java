package com.inventory.backend.service;

import com.inventory.backend.dto.ManufacturingDTO;
import com.inventory.backend.model.*;
import com.inventory.backend.repository.*;
import com.inventory.backend.security.CustomUserDetails;
import com.inventory.backend.tenant.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class ManufacturingService {
    private final ManufacturingBomRepository bomRepository;
    private final ProductionOrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final BranchRepository branchRepository;
    private final StockLedgerService stockLedgerService;
    private final WarehouseStockService warehouseStockService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<ManufacturingDTO.Bom> boms() {
        List<ManufacturingBom> rows = BranchContext.getCurrentBranchId() == null
                ? bomRepository.findAllByOrderByCreatedAtDesc()
                : bomRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId());
        return rows.stream().map(this::bomDto).toList();
    }

    public ManufacturingDTO.Bom createBom(ManufacturingDTO.BomRequest request) {
        if (request == null || request.productId() == null
                || request.name() == null || request.name().isBlank()
                || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("A BOM needs a finished product, name, and at least one component.");
        }
        Product output = productRepository.findByIdWithLock(request.productId())
                .orElseThrow(() -> new IllegalArgumentException("Finished product was not found."));
        if (!output.isActive()) throw new IllegalArgumentException("Inactive products cannot be manufactured.");
        int batchSize = request.batchSize() == null ? 1 : request.batchSize();
        if (batchSize <= 0) throw new IllegalArgumentException("BOM batch size must be positive.");

        Set<Long> seen = new HashSet<>();
        for (ManufacturingDTO.BomLineRequest line : request.items()) {
            if (line == null || line.componentProductId() == null || line.quantity() == null
                    || line.quantity() <= 0 || !seen.add(line.componentProductId())) {
                throw new IllegalArgumentException("BOM components must be unique and have positive quantities.");
            }
            if (line.componentProductId().equals(output.getId())) {
                throw new IllegalArgumentException("A finished product cannot be its own BOM component.");
            }
        }

        List<ManufacturingBom> previousVersions =
                bomRepository.findByProduct_IdOrderByVersionDesc(output.getId());
        int version = previousVersions.isEmpty() ? 1 : previousVersions.get(0).getVersion() + 1;
        previousVersions.stream().filter(bom -> "ACTIVE".equals(bom.getStatus()))
                .forEach(bom -> bom.setStatus("INACTIVE"));

        ManufacturingBom bom = new ManufacturingBom();
        bom.setProduct(output);
        bom.setBranch(selectedBranch());
        bom.setVersion(version);
        bom.setName(request.name().trim());
        bom.setBatchSize(batchSize);
        bom.setStatus("ACTIVE");
        bom.setCreatedBy(currentUser());
        for (ManufacturingDTO.BomLineRequest line : request.items()) {
            Product component = productRepository.findById(line.componentProductId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "BOM component was not found: id=" + line.componentProductId()));
            if (!component.isActive()) {
                throw new IllegalArgumentException("Inactive products cannot be BOM components.");
            }
            ManufacturingBomItem item = new ManufacturingBomItem();
            item.setBom(bom);
            item.setComponent(component);
            item.setQuantity(line.quantity());
            item.setNotes(blankToNull(line.notes()));
            bom.getItems().add(item);
        }
        ManufacturingBom saved = bomRepository.save(bom);
        audit("MANUFACTURING_BOM_CREATED", "MANUFACTURING_BOM", saved.getId(), saved.getName());
        return bomDto(saved);
    }

    @Transactional(readOnly = true)
    public List<ManufacturingDTO.ProductionOrder> orders() {
        List<ProductionOrder> rows = BranchContext.getCurrentBranchId() == null
                ? orderRepository.findAllByOrderByCreatedAtDesc()
                : orderRepository.findByBranch_IdOrderByCreatedAtDesc(BranchContext.getCurrentBranchId());
        return rows.stream().map(this::orderDto).toList();
    }

    public ManufacturingDTO.ProductionOrder createOrder(ManufacturingDTO.ProductionRequest request) {
        if (request == null || request.bomId() == null || request.warehouseId() == null
                || request.quantity() == null || request.quantity() <= 0) {
            throw new IllegalArgumentException("A BOM, warehouse, and positive production quantity are required.");
        }
        if (request.idempotencyKey() == null || request.idempotencyKey().isBlank()) {
            throw new IllegalArgumentException("An idempotency key is required to create a production order.");
        }
        String idempotencyKey = request.idempotencyKey().trim();
        if (idempotencyKey.length() > 100) {
            throw new IllegalArgumentException("The idempotency key cannot exceed 100 characters.");
        }
        ProductionOrder existing = orderRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            requireSelectedBranch(existing.getBranch());
            if (!existing.getBom().getId().equals(request.bomId())
                    || !existing.getWarehouse().getId().equals(request.warehouseId())
                    || !existing.getTargetQuantity().equals(request.quantity())) {
                throw new IllegalArgumentException("This idempotency key was already used for a different production order.");
            }
            return orderDto(existing);
        }

        ManufacturingBom bom = bomRepository.findById(request.bomId())
                .orElseThrow(() -> new IllegalArgumentException("BOM not found: id=" + request.bomId()));
        requireSelectedBranch(bom.getBranch());
        if (!"ACTIVE".equals(bom.getStatus())) throw new IllegalArgumentException("Only an active BOM can be used.");
        if (request.quantity() % bom.getBatchSize() != 0) {
            throw new IllegalArgumentException("Production quantity must be a multiple of BOM batch size "
                    + bom.getBatchSize() + ".");
        }
        Warehouse warehouse = warehouseRepository.findById(request.warehouseId())
                .orElseThrow(() -> new IllegalArgumentException("Production warehouse was not found."));
        requireWarehouseBranch(warehouse);

        ProductionOrder order = new ProductionOrder();
        order.setOrderNumber("PROD-TMP-" + UUID.randomUUID());
        order.setBom(bom);
        order.setProduct(bom.getProduct());
        order.setWarehouse(warehouse);
        order.setBranch(warehouse.getBranch());
        order.setTargetQuantity(request.quantity());
        order.setExpectedDate(request.expectedDate());
        order.setIdempotencyKey(idempotencyKey);
        order.setCreatedBy(currentUser());

        BigDecimal totalCost = BigDecimal.ZERO;
        int batches = request.quantity() / bom.getBatchSize();
        for (ManufacturingBomItem bomItem : bom.getItems()) {
            int requiredQuantity = Math.multiplyExact(bomItem.getQuantity(), batches);
            Product component = bomItem.getComponent();
            int available = warehouseStockService.quantityIn(component.getId(), warehouse.getId());
            if (available < requiredQuantity) {
                throw new IllegalArgumentException(String.format(
                        "Insufficient stock for component '%s'. Available: %d, required: %d.",
                        component.getName(), available, requiredQuantity));
            }
            BigDecimal unitCost = warehouseStockService.unitCostOf(component.getId(), warehouse.getId());
            if (unitCost == null) unitCost = component.getPurchasePrice();
            if (unitCost == null) unitCost = BigDecimal.ZERO;
            ProductionOrderMaterial material = new ProductionOrderMaterial();
            material.setProductionOrder(order);
            material.setComponent(component);
            material.setRequiredQuantity(requiredQuantity);
            material.setUnitCost(unitCost.setScale(4, RoundingMode.HALF_UP));
            order.getMaterials().add(material);
            totalCost = totalCost.add(material.getUnitCost().multiply(BigDecimal.valueOf(requiredQuantity)));
        }
        order.setTotalMaterialCost(totalCost.setScale(2, RoundingMode.HALF_UP));
        ProductionOrder saved = orderRepository.saveAndFlush(order);
        saved.setOrderNumber(String.format("PROD-%06d", saved.getId()));
        saved = orderRepository.save(saved);
        audit("PRODUCTION_ORDER_CREATED", "PRODUCTION_ORDER", saved.getId(), saved.getOrderNumber());
        return orderDto(saved);
    }

    public ManufacturingDTO.ProductionOrder startOrder(Long id) {
        ProductionOrder order = requireOrderForUpdate(id);
        requireSelectedBranch(order.getBranch());
        if (!"PLANNED".equals(order.getStatus())) {
            throw new IllegalArgumentException("Only a planned production order can be started.");
        }
        order.setStatus("IN_PROGRESS");
        ProductionOrder saved = orderRepository.save(order);
        audit("PRODUCTION_ORDER_STARTED", "PRODUCTION_ORDER", saved.getId(), saved.getOrderNumber());
        return orderDto(saved);
    }

    public ManufacturingDTO.ProductionOrder completeOrder(Long id) {
        ProductionOrder order = requireOrderForUpdate(id);
        requireSelectedBranch(order.getBranch());
        if ("COMPLETED".equals(order.getStatus())) return orderDto(order);
        if (!List.of("PLANNED", "IN_PROGRESS").contains(order.getStatus())) {
            throw new IllegalArgumentException("Only a planned or in-progress production order can be completed.");
        }
        String receiptGroup = "PROD-" + order.getId() + "-RECEIPT";
        if (stockLedgerService.alreadyPosted(receiptGroup)) {
            throw new IllegalStateException("Production movements exist but the order is not completed; investigate before retrying.");
        }

        User actor = currentUser();
        BigDecimal totalCost = BigDecimal.ZERO;
        for (ProductionOrderMaterial material : order.getMaterials()) {
            BigDecimal currentUnitCost = warehouseStockService.unitCostOf(
                    material.getComponent().getId(), order.getWarehouse().getId());
            if (currentUnitCost == null) currentUnitCost = material.getUnitCost();
            StockMovement movement = postComponentConsumption(order, material, currentUnitCost, actor);
            BigDecimal consumedUnitCost = movement.getUnitCost() == null
                    ? currentUnitCost : movement.getUnitCost();
            material.setUnitCost(consumedUnitCost);
            totalCost = totalCost.add(consumedUnitCost
                    .multiply(BigDecimal.valueOf(material.getRequiredQuantity())));
        }
        BigDecimal outputUnitCost = totalCost.divide(
                BigDecimal.valueOf(order.getTargetQuantity()), 4, RoundingMode.HALF_UP);
        stockLedgerService.post(StockMovement.TYPE_PRODUCTION_RECEIPT,
                order.getProduct().getId(), order.getWarehouse().getId(),
                order.getTargetQuantity(), order.getOrderNumber(),
                "Finished product receipt",
                "Produced from BOM " + order.getBom().getName(),
                outputUnitCost, receiptGroup, StockMovement.Status.APPROVED, actor);
        order.setCompletedQuantity(order.getTargetQuantity());
        order.setTotalMaterialCost(totalCost.setScale(2, RoundingMode.HALF_UP));
        order.setStatus("COMPLETED");
        order.setCompletedBy(actor);
        order.setCompletedAt(LocalDateTime.now());
        ProductionOrder saved = orderRepository.save(order);
        audit("PRODUCTION_ORDER_COMPLETED", "PRODUCTION_ORDER", saved.getId(), saved.getOrderNumber());
        return orderDto(saved);
    }

    public ManufacturingDTO.ProductionOrder cancelOrder(Long id) {
        ProductionOrder order = requireOrderForUpdate(id);
        requireSelectedBranch(order.getBranch());
        if (!List.of("PLANNED", "IN_PROGRESS").contains(order.getStatus())) {
            throw new IllegalArgumentException("Only an open production order can be cancelled.");
        }
        order.setStatus("CANCELLED");
        ProductionOrder saved = orderRepository.save(order);
        audit("PRODUCTION_ORDER_CANCELLED", "PRODUCTION_ORDER", saved.getId(), saved.getOrderNumber());
        return orderDto(saved);
    }

    private ManufacturingDTO.Bom bomDto(ManufacturingBom bom) {
        return new ManufacturingDTO.Bom(bom.getId(), bom.getProduct().getId(),
                bom.getProduct().getName(), bom.getProduct().getSku(),
                bom.getVersion(), bom.getName(), bom.getBatchSize(), bom.getStatus(),
                bom.getItems().stream().map(item -> new ManufacturingDTO.BomItem(
                        item.getId(), item.getComponent().getId(), item.getComponent().getName(),
                        item.getComponent().getSku(), item.getQuantity(), item.getNotes())).toList(),
                bom.getCreatedAt());
    }

    private ManufacturingDTO.ProductionOrder orderDto(ProductionOrder order) {
        return new ManufacturingDTO.ProductionOrder(order.getId(), order.getOrderNumber(),
                order.getBom().getId(), order.getBom().getName(),
                order.getProduct().getId(), order.getProduct().getName(), order.getProduct().getSku(),
                order.getWarehouse().getId(), order.getWarehouse().getName(),
                order.getTargetQuantity(), order.getCompletedQuantity(), order.getStatus(),
                order.getExpectedDate(), order.getTotalMaterialCost(),
                order.getMaterials().stream().map(material -> new ManufacturingDTO.ProductionMaterial(
                        material.getId(), material.getComponent().getId(),
                        material.getComponent().getName(), material.getComponent().getSku(),
                        material.getRequiredQuantity(), material.getUnitCost())).toList(),
                order.getCreatedAt(), order.getCompletedAt());
    }

    private StockMovement postComponentConsumption(ProductionOrder order,
                                                   ProductionOrderMaterial material,
                                                   BigDecimal currentUnitCost,
                                                   User actor) {
        String group = "PROD-" + order.getId() + "-COMP-" + material.getComponent().getId();
        if (stockLedgerService.alreadyPosted(group)) {
            throw new IllegalStateException("A production component movement already exists; investigate before retrying.");
        }
        return stockLedgerService.post(StockMovement.TYPE_PRODUCTION_CONSUMPTION,
                material.getComponent().getId(), order.getWarehouse().getId(),
                -material.getRequiredQuantity(), order.getOrderNumber(),
                "Production component consumption",
                "Consumed for production order " + order.getOrderNumber(),
                currentUnitCost, group, StockMovement.Status.APPROVED, actor);
    }

    private ProductionOrder requireOrderForUpdate(Long id) {
        return orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Production order not found: id=" + id));
    }

    private Branch selectedBranch() {
        String id = BranchContext.getCurrentBranchId();
        return id == null ? null : branchRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Selected branch was not found."));
    }

    private void requireSelectedBranch(Branch branch) {
        String id = BranchContext.getCurrentBranchId();
        if (id != null && (branch == null || !id.equals(branch.getId()))) {
            throw new IllegalArgumentException("Record is not available in the selected branch.");
        }
    }

    private void requireWarehouseBranch(Warehouse warehouse) {
        String id = BranchContext.getCurrentBranchId();
        if (id != null && (warehouse.getBranch() == null || !id.equals(warehouse.getBranch().getId()))) {
            throw new IllegalArgumentException("Production warehouse is not in the selected branch.");
        }
    }

    private User currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details
                ? details.getUser() : null;
    }

    private void audit(String action, String entityType, Long id, String detail) {
        User actor = currentUser();
        auditLogService.log(actor == null ? null : actor.getId(),
                actor == null ? "system" : actor.getUsername(),
                action, entityType, String.valueOf(id), detail);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
