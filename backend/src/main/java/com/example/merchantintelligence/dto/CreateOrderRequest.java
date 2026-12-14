package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to create a Razorpay order via {@code POST /api/create-order}.
 */
public record CreateOrderRequest(
    @NotNull(message = "Amount in paise is required.")
    @Min(value = 100, message = "Minimum order amount is 100 paise (₹1.00).")
    Integer amount,

    @Size(max = 10, message = "Currency must be at most 10 characters.")
    String currency,

    @Size(max = 40, message = "Receipt must be at most 40 characters.")
    String receipt
) {
}
