package com.example.merchantintelligence.dto;

/**
 * Order payload returned to the frontend so it can open Razorpay Standard Checkout.
 * Contains only the public {@code key_id} — never {@code KEY_SECRET}.
 */
public record CreateOrderResponse(
    String order_id,
    int amount,
    String currency,
    String key_id
) {
}
