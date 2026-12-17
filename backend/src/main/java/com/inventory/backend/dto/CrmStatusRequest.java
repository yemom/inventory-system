package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for a CRM lead or quotation status change. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrmStatusRequest {

    @NotBlank(message = "A status is required.")
    @Size(max = 40, message = "Status must not exceed 40 characters.")
    private String status;
}
