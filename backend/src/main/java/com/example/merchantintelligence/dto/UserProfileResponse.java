package com.example.merchantintelligence.dto;

import com.example.merchantintelligence.model.MerchantUser;

/**
 * Authenticated merchant profile returned to the frontend.
 */
public record UserProfileResponse(
    String email,
    String fullName,
    String pictureUrl,
    String merchantName,
    String activeMerchantId,
    String authProvider
) {
  public static UserProfileResponse from(MerchantUser user) {
    return new UserProfileResponse(
        user.getEmail(),
        user.getFullName(),
        user.getPictureUrl(),
        user.getMerchantName(),
        user.getActiveMerchantId(),
        user.getAuthProvider()
    );
  }
}
