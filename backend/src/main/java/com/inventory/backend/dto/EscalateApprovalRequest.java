package com.inventory.backend.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Optional reason attached to an approval escalation. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EscalateApprovalRequest {

    @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
    private String reason;
}
