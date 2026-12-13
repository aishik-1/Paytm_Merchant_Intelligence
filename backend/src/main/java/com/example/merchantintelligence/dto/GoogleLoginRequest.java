package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload carrying the Google Identity Services ID token credential.
 */
public record GoogleLoginRequest(
    @NotBlank(message = "Google ID token credential is required.")
    String idToken
) {
}
