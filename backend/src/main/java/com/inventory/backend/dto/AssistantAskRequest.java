package com.inventory.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Validated request body for asking the business assistant a question. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssistantAskRequest {

    @NotBlank(message = "A question is required.")
    @Size(max = 1000, message = "Question must not exceed 1000 characters.")
    private String question;

    /** Optional epoch-millisecond range start. */
    private Long from;

    /** Optional epoch-millisecond range end. */
    private Long to;
}
