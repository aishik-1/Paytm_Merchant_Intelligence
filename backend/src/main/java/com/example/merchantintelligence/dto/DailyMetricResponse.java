package com.example.merchantintelligence.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Aggregated successful transaction total for a single calendar day.
 */
public record DailyMetricResponse(
    LocalDate date,
    BigDecimal total
) {
}
