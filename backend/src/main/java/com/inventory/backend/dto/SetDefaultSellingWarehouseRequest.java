package com.inventory.backend.dto;

import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request body selecting a branch's default selling warehouse. Null clears it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetDefaultSellingWarehouseRequest {

    @Positive(message = "warehouseId must be a positive id.")
    private Long warehouseId;
}
