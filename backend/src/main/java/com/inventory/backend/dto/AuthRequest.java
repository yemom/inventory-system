package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthRequest {
    /** Email address OR username — both are accepted at the login endpoint. */
    @NotBlank(message = "Email or username is required")
    private String identifier;
    @NotBlank(message = "Password is required")
    private String password;
}
