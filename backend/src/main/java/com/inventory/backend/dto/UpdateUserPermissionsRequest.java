package com.inventory.backend.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Validated request body replacing a user's permission overrides. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserPermissionsRequest {

    @NotNull(message = "A permissions list is required (may be empty).")
    private List<String> permissions;
}
