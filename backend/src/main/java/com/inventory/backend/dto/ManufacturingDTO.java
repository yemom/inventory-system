package com.inventory.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ManufacturingDTO {
    private ManufacturingDTO() {}

    public record BomLineRequest(
            @NotNull(message = "A component product is required.")
            Long componentProductId,
            @NotNull(message = "A component quantity is required.")
            @Min(value = 1, message = "Component quantity must be at least 1.")
            Integer quantity,
            @Size(max = 255, message = "Notes must not exceed 255 characters.")
            String notes) {}

    public record BomRequest(
            @NotNull(message = "A product is required.")
            Long productId,
            @Size(max = 120, message = "Name must not exceed 120 characters.")
            String name,
            @Min(value = 1, message = "Batch size must be at least 1.")
            Integer batchSize,
            @NotEmpty(message = "A bill of materials needs at least one component.")
            @Valid
            List<BomLineRequest> items) {}

    public record BomItem(
            Long id, Long componentProductId, String componentName,
            String componentSku, Integer quantity, String notes) {}

    public record Bom(
            Long id, Long productId, String productName, String productSku,
            Integer version, String name, Integer batchSize, String status,
            List<BomItem> items, LocalDateTime createdAt) {}

    public record ProductionRequest(
            @NotNull(message = "A bill of materials is required.")
            Long bomId,
            @NotNull(message = "A warehouse is required.")
            Long warehouseId,
            @NotNull(message = "A production quantity is required.")
            @Min(value = 1, message = "Production quantity must be at least 1.")
            Integer quantity,
            LocalDate expectedDate,
            @Size(max = 100, message = "Idempotency key must not exceed 100 characters.")
            String idempotencyKey) {}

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
