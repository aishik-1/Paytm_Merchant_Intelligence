package com.example.merchantintelligence.dto;

/**
 * Auth response containing the backend session JWT and authenticated merchant user profile.
 */
public record AuthResponse(
    String token,
    UserProfileResponse user
) {
}
