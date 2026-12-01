package com.inventory.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OrganizationProvisionRequest(
        @NotBlank @Size(max = 180) String name,
        @NotBlank @Size(min = 3, max = 80) @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
        @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @NotBlank @Size(max = 80) String timezone,
        @NotBlank @Size(max = 60) String adminUsername,
        @NotBlank @Email @Size(max = 120) String adminEmail,
        @NotBlank @Size(max = 100) String adminFirstName,
        @NotBlank @Size(max = 100) String adminLastName,
        @NotBlank @Size(min = 12, max = 128) String adminPassword) {
}
