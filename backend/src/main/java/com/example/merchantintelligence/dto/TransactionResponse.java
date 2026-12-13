package com.example.merchantintelligence.dto;

import com.example.merchantintelligence.model.Transaction;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Public API representation of a merchant transaction record.
 */
public record TransactionResponse(
    Long id,
    String referenceId,
    String customerLabel,
    String paymentMethod,
    String paymentChannel,
    BigDecimal amount,
    BigDecimal feeAmount,
    BigDecimal settledAmount,
    String status,
    String failureReason,
    String settlementStatus,
    String settlementBatchId,
    LocalDateTime transactionTime,
    LocalDateTime settledAt
) {
  /**
   * Maps a JPA {@link Transaction} entity into an immutable response DTO.
   */
  public static TransactionResponse from(Transaction transaction) {
    return new TransactionResponse(
        transaction.getId(),
        transaction.getReferenceId(),
        transaction.getCustomerLabel(),
        transaction.getPaymentMethod(),
        transaction.getPaymentChannel(),
        transaction.getAmount(),
        transaction.getFeeAmount(),
        transaction.getSettledAmount(),
        transaction.getStatus(),
        transaction.getFailureReason(),
        transaction.getSettlementStatus(),
        transaction.getSettlementBatchId(),
        transaction.getTransactionTime(),
        transaction.getSettledAt()
    );
  }
}
