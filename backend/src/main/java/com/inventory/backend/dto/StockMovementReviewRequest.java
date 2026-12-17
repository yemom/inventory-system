package com.inventory.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Optional reviewer note attached to a stock movement approval or rejection. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockMovementReviewRequest {

    @Size(max = 500, message = "Note must not exceed 500 characters.")
    private String note;
}
