package com.example.merchantintelligence.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Webhook / ingestion payload representing a live incoming payment event across UPI/Card/Wallet apps.
 */
public record LivePaymentIngestRequest(
    @Size(max = 64)
    String referenceId,

    @NotBlank(message = "Customer label is required.")
    @Size(max = 120)
    String customerLabel,

    @NotBlank(message = "Payment method is required (UPI, CARD, WALLET, NETBANKING).")
    String paymentMethod,

    @Size(max = 60)
    String paymentChannel,

    @NotNull(message = "Amount is required.")
    @DecimalMin(value = "1.00", message = "Amount must be at least ₹1.00.")
    BigDecimal amount,

    @NotBlank(message = "Status is required (SUCCESS, FAILED, PENDING).")
    String status,

    @Size(max = 120)
    String failureReason
) {
}
