package com.inventory.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for delegating an approval request. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DelegateApprovalRequest {

    @NotNull(message = "targetUserId is required.")
    private Long targetUserId;

    @Size(max = 1000, message = "Note must not exceed 1000 characters.")
    private String note;
}
