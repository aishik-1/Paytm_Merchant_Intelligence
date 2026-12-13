package com.example.merchantintelligence.dto;

import java.math.BigDecimal;

/**
 * Summary KPIs displayed on the merchant overview dashboard.
 */
public record DashboardResponse(
    BigDecimal totalTransactionValue,
    long totalTransactions,
    long successfulTransactions,
    long failedTransactions,
    double successRate
) {
}
