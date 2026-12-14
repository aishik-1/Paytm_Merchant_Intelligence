package com.example.merchantintelligence.dto;

/**
 * Result returned by {@code POST /api/verify-payment}.
 */
public record VerifyPaymentResponse(
    boolean verified,
    String status,
    String paymentId,
    String orderId,
    String message,
    TransactionResponse transaction
) {
}
