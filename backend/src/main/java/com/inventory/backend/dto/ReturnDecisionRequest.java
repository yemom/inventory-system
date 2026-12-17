package com.inventory.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Optional reviewer note attached to a return approval or rejection. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnDecisionRequest {

    @Size(max = 1000, message = "Note must not exceed 1000 characters.")
    private String note;
}
