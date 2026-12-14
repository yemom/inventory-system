package com.inventory.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class UpdateProductRequest {
    private String sku;
    private String barcode;
    private String name;
    private String unit;
    private String description;
    private Long categoryId;
    @DecimalMin(value = "0.00", message = "purchasePrice cannot be negative")
    private BigDecimal purchasePrice;
    @DecimalMin(value = "0.00", message = "sellingPrice cannot be negative")
    private BigDecimal sellingPrice;
    @DecimalMin(value = "0.00", message = "minSellingPrice cannot be negative")
    private BigDecimal minSellingPrice;
    @Min(value = 0, message = "minStockLevel cannot be negative")
    private Integer minStockLevel;
    @Min(value = 0, message = "maxStockLevel cannot be negative")
    private Integer maxStockLevel;
    @Min(value = 0, message = "reorderLevel cannot be negative")
    private Integer reorderLevel;
    private Boolean batchTracked;
    private Boolean expiryTracked;
    private Boolean active;
}
