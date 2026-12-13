package com.example.merchantintelligence.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Settlement summary, batch breakdown, and discrepancy/unmatched exception queue.
 */
public record ReconciliationResponse(
    SettlementSummary summary,
    List<SettlementBatch> batches,
    List<ReconciliationException> exceptions
) {

  public record SettlementSummary(
      long totalSuccessfulCount,
      long settledCount,
      long pendingSettlementCount,
      long unmatchedCount,
      long discrepancyCount,
      BigDecimal grossSuccessfulAmount,
      BigDecimal totalFeesDeducted,
      BigDecimal expectedNetAmount,
      BigDecimal actualSettledAmount,
      BigDecimal pendingSettlementAmount,
      BigDecimal unmatchedAmount,
      BigDecimal totalDiscrepancyGap,
      double reconciledRatePct
  ) {
  }

  public record SettlementBatch(
      String batchId,
      long transactionCount,
      BigDecimal grossAmount,
      BigDecimal feeAmount,
      BigDecimal settledAmount,
      long discrepancyCount,
      LocalDateTime settledAt
  ) {
  }

  public record ReconciliationException(
      String referenceId,
      String customerLabel,
      String paymentChannel,
      String settlementStatus,
      String settlementBatchId,
      BigDecimal grossAmount,
      BigDecimal feeAmount,
      BigDecimal expectedNetAmount,
      BigDecimal actualSettledAmount,
      BigDecimal varianceAmount,
      LocalDateTime transactionTime
  ) {
  }
}
