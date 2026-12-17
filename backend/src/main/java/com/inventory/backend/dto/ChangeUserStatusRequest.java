package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for changing a staff account status. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeUserStatusRequest {

    @NotBlank(message = "A status is required.")
    @Size(max = 20, message = "Status must not exceed 20 characters.")
    private String status;
}
