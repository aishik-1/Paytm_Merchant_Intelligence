package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Payload returned by Razorpay Checkout modal for server-side HMAC-SHA256 verification.
 */
public record VerifyPaymentRequest(
    @NotBlank(message = "razorpay_payment_id is required.")
    String razorpay_payment_id,

    @NotBlank(message = "razorpay_order_id is required.")
    String razorpay_order_id,

    @NotBlank(message = "razorpay_signature is required.")
    String razorpay_signature,

    Integer amount
) {
}
