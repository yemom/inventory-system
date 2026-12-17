package com.inventory.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Validated request body for raising a sales or purchase return. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReturnRequest {

    @NotEmpty(message = "A return needs at least one line.")
    @Valid
    private List<Line> lines;

    @Size(max = 500, message = "Reason must not exceed 500 characters.")
    private String reason;

    @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
    private String notes;

    /** One returned item: the order line and how many units come back. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {

        @NotNull(message = "Each return line needs an itemId.")
        private Long itemId;

        @NotNull(message = "Each return line needs a quantity.")
        @Min(value = 1, message = "Returned quantity must be at least 1.")
        private Integer quantity;
    }
}
