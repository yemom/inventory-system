package com.inventory.backend.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ProductDTO {
    private Long id;
    private String sku;
    private String barcode;
    private String name;
    private String unit;
    private String description;
    private Long categoryId;
    private String categoryName;
    private BigDecimal purchasePrice;
    private BigDecimal sellingPrice;
    private BigDecimal minSellingPrice;
    private Integer minStockLevel;
    private Integer maxStockLevel;
    private Integer reorderLevel;
    private Integer quantity; // available stock in warehouse query, or physical on-hand in global query
    private Integer physicalQuantity;
    private Integer reservedQuantity;
    private Integer availableQuantity;
    private Long warehouseId; // populated when queried for a specific warehouse
    private boolean sellable;
    private boolean batchTracked;
    private boolean expiryTracked;
    private boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
