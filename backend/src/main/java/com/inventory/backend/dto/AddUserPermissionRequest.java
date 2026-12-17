package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body granting a single permission override. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddUserPermissionRequest {

    @NotBlank(message = "A permission is required.")
    @Size(max = 100, message = "Permission must not exceed 100 characters.")
    private String permission;
}
