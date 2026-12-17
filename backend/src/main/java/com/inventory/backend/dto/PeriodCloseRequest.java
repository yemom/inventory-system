package com.inventory.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Optional notes attached to an accounting period close. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PeriodCloseRequest {

    @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
    private String notes;
}
