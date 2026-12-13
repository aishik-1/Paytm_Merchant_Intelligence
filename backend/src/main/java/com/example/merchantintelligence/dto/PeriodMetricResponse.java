package com.example.merchantintelligence.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Aggregated payment volume and reliability metrics for a daily, weekly, or monthly bucket.
 */
public record PeriodMetricResponse(
    String label,
    LocalDate startDate,
    LocalDate endDate,
    BigDecimal totalAmount,
    long transactionCount,
    long successfulCount,
    long failedCount,
    double successRate
) {
}
