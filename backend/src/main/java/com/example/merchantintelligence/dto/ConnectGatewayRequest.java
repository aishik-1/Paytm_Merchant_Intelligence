package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to connect a merchant payment gateway (Razorpay Test/Live or Paytm Sandbox).
 */
public record ConnectGatewayRequest(
    @NotBlank(message = "Provider is required (RAZORPAY or PAYTM_SANDBOX).")
    String provider,

    @NotBlank(message = "Merchant ID or Key ID is required.")
    @Size(max = 64, message = "Merchant ID must be at most 64 characters.")
    String merchantId,

    @Size(max = 120, message = "Display name must be at most 120 characters.")
    String displayName,

    @Size(max = 200, message = "API secret is too long.")
    String apiSecret
) {
}
