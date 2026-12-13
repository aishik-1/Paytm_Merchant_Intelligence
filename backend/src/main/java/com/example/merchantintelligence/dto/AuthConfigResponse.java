package com.example.merchantintelligence.dto;

/**
 * Public auth configuration delivered to the frontend so it knows whether Google Sign-In is enabled.
 */
public record AuthConfigResponse(
    boolean googleEnabled,
    String googleClientId,
    boolean demoLoginEnabled
) {
}
