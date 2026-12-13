package com.example.merchantintelligence.dto;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Payment channel breakdown and headline insight for the merchant dashboard.
 */
public record InsightsResponse(
    String topPaymentMethod,
    Map<String, BigDecimal> paymentMethodTotals,
    String message
) {
}
