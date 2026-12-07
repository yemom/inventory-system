package com.inventory.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ManufacturingDTO {
    private ManufacturingDTO() {}

    public record BomLineRequest(Long componentProductId, Integer quantity, String notes) {}

    public record BomRequest(
            Long productId, String name, Integer batchSize, List<BomLineRequest> items) {}

    public record BomItem(
            Long id, Long componentProductId, String componentName,
            String componentSku, Integer quantity, String notes) {}

    public record Bom(
            Long id, Long productId, String productName, String productSku,
            Integer version, String name, Integer batchSize, String status,
            List<BomItem> items, LocalDateTime createdAt) {}

    public record ProductionRequest(
            Long bomId, Long warehouseId, Integer quantity,
            LocalDate expectedDate, String idempotencyKey) {}

    public record ProductionMaterial(
            Long id, Long componentProductId, String componentName,
            String componentSku, Integer requiredQuantity, BigDecimal unitCost) {}

    public record ProductionOrder(
            Long id, String orderNumber, Long bomId, String bomName,
            Long productId, String productName, String productSku,
            Long warehouseId, String warehouseName, Integer targetQuantity,
            Integer completedQuantity, String status, LocalDate expectedDate,
            BigDecimal totalMaterialCost, List<ProductionMaterial> materials,
            LocalDateTime createdAt, LocalDateTime completedAt) {}
}
