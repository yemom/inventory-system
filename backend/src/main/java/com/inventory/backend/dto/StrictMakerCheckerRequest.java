package com.inventory.backend.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request body toggling strict maker-checker enforcement for the organization. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrictMakerCheckerRequest {

    @NotNull(message = "strictMakerChecker is required.")
    private Boolean strictMakerChecker;
}
