package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for an administrator-initiated password reset. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminResetPasswordRequest {

    @NotBlank(message = "A temporary password is required.")
    @Size(min = 8, max = 100, message = "Temporary password must be 8-100 characters.")
    private String temporaryPassword;
}
