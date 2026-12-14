package com.example.merchantintelligence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.example.merchantintelligence.dto.ReconciliationResponse;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReconciliationServiceTest {

  @Mock
  private TransactionRepository repository;

  @InjectMocks
  private ReconciliationService reconciliationService;

  @Test
  void calculatesSettlementSummaryBatchesAndDiscrepancyGap() {
    LocalDateTime now = LocalDateTime.now().minusDays(2);

    List<Transaction> successful = List.of(
        new Transaction(
            "PMI-1", "Aarav Traders", "UPI", "PAYTM_UPI_QR",
            new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
            "SUCCESS", null, "SETTLED", "SET-20261211", now, now.plusDays(1)
        ),
        new Transaction(
            "PMI-2", "Neha Boutique", "CARD", "CREDIT_CARD",
            new BigDecimal("2000.00"), new BigDecimal("37.00"), new BigDecimal("1900.00"),
            "SUCCESS", null, "DISCREPANCY", "SET-20261211", now, now.plusDays(1)
        ),
        new Transaction(
            "PMI-3", "Priya Mart", "WALLET", "PAYTM_WALLET",
            new BigDecimal("500.00"), new BigDecimal("4.25"), BigDecimal.ZERO,
            "SUCCESS", null, "UNMATCHED", null, now, null
        )
    );

    when(repository.findByMerchantIdAndStatusIgnoreCaseOrderByTransactionTimeDesc(
        Transaction.DEFAULT_DEMO_MERCHANT_ID, "SUCCESS"))
        .thenReturn(successful);

    ReconciliationResponse report = reconciliationService.getReconciliationReport();

    assertThat(report.summary().totalSuccessfulCount()).isEqualTo(3);
    assertThat(report.summary().settledCount()).isEqualTo(1);
    assertThat(report.summary().discrepancyCount()).isEqualTo(1);
    assertThat(report.summary().unmatchedCount()).isEqualTo(1);
    assertThat(report.summary().grossSuccessfulAmount()).isEqualByComparingTo("3500.00");
    assertThat(report.summary().totalFeesDeducted()).isEqualByComparingTo("41.25");
    assertThat(report.summary().expectedNetAmount()).isEqualByComparingTo("3458.75");
    assertThat(report.summary().actualSettledAmount()).isEqualByComparingTo("2900.00");
    assertThat(report.summary().totalDiscrepancyGap()).isEqualByComparingTo("63.00");
    assertThat(report.summary().unmatchedAmount()).isEqualByComparingTo("495.75");

    assertThat(report.batches()).hasSize(1);
    assertThat(report.batches().get(0).discrepancyCount()).isEqualTo(1);
    assertThat(report.exceptions()).hasSize(2);
  }
}
