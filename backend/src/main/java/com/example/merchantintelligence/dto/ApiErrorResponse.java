package com.example.merchantintelligence.dto;

import java.time.Instant;

/**
 * Standardized JSON error payload returned by {@code GlobalExceptionHandler}.
 */
public record ApiErrorResponse(
    Instant timestamp,
    int status,
    String error,
    String message,
    String path
) {
}
