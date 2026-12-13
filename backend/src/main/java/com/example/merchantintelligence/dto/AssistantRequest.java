package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for the AI Merchant Assistant endpoint.
 */
public record AssistantRequest(
    @NotBlank(message = "Question must not be blank.")
    @Size(max = 500, message = "Question must contain at most 500 characters.")
    String question
) {
}
