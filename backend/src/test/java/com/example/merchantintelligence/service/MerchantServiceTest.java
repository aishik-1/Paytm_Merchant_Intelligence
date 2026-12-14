package com.example.merchantintelligence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.merchantintelligence.dto.AssistantResponse;
import com.example.merchantintelligence.dto.DailyMetricResponse;
import com.example.merchantintelligence.dto.DashboardResponse;
import com.example.merchantintelligence.dto.InsightsResponse;
import com.example.merchantintelligence.dto.PeriodMetricResponse;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MerchantServiceTest {

  private static final String MID = Transaction.DEFAULT_DEMO_MERCHANT_ID;

  @Mock
  private TransactionRepository repository;

  @InjectMocks
  private MerchantService service;

  private List<Transaction> sampleTransactions;

  @BeforeEach
  void setUp() {
    LocalDateTime today = LocalDate.now().atTime(11, 30);
    LocalDateTime yesterday = today.minusDays(1);

    sampleTransactions = List.of(
        new Transaction("TX-1", "Customer A", "UPI", new BigDecimal("1200.00"), "SUCCESS", today),
        new Transaction("TX-2", "Customer B", "CARD", new BigDecimal("2500.00"), "SUCCESS", yesterday),
        new Transaction("TX-3", "Customer C", "UPI", new BigDecimal("400.00"), "FAILED", today),
        new Transaction("TX-4", "Customer D", "WALLET", new BigDecimal("300.00"), "PENDING", yesterday)
    );
  }

  @Test
  void dashboardComputesAccurateTotalsAndSuccessRateFromAggregates() {
    when(repository.countByMerchantId(MID)).thenReturn(4L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(MID, "SUCCESS")).thenReturn(2L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(MID, "FAILED")).thenReturn(1L);
    when(repository.sumAmountByMerchantAndStatus(MID, "SUCCESS")).thenReturn(new BigDecimal("3700.00"));

    DashboardResponse result = service.dashboard();

    assertThat(result.totalTransactionValue()).isEqualByComparingTo("3700.00");
    assertThat(result.totalTransactions()).isEqualTo(4);
    assertThat(result.successfulTransactions()).isEqualTo(2);
    assertThat(result.failedTransactions()).isEqualTo(1);
    assertThat(result.successRate()).isEqualTo(50.0);
  }

  @Test
  void dailyGroupsSuccessfulTransactionsAscending() {
    when(repository.findByMerchantIdAndStatusIgnoreCaseOrderByTransactionTimeAsc(MID, "SUCCESS"))
        .thenReturn(List.of(sampleTransactions.get(1), sampleTransactions.get(0)));

    List<DailyMetricResponse> daily = service.daily();

    assertThat(daily).hasSize(2);
    assertThat(daily.get(0).date()).isEqualTo(LocalDate.now().minusDays(1));
    assertThat(daily.get(0).total()).isEqualByComparingTo("2500.00");
    assertThat(daily.get(1).date()).isEqualTo(LocalDate.now());
    assertThat(daily.get(1).total()).isEqualByComparingTo("1200.00");
  }

  @Test
  void periodAnalyticsComputesWeeklyBucketsAndRejectsInvalidGranularity() {
    when(repository.findByMerchantIdAndTransactionTimeBetweenOrderByTransactionTimeAsc(
        eq(MID), any(), any()))
        .thenReturn(sampleTransactions);

    List<PeriodMetricResponse> weekly = service.periodAnalytics("weekly");
    assertThat(weekly).isNotEmpty();

    assertThatThrownBy(() -> service.periodAnalytics("yearly"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("daily, weekly, monthly");
  }

  @Test
  void insightsIdentifiesTopPaymentMethod() {
    when(repository.summarizeSuccessfulByMerchantAndPaymentMethod(MID)).thenReturn(List.of(
        new Object[]{"CARD", new BigDecimal("2500.00"), 1L},
        new Object[]{"UPI", new BigDecimal("1200.00"), 1L}
    ));

    InsightsResponse insights = service.insights();

    assertThat(insights.topPaymentMethod()).isEqualTo("CARD");
    assertThat(insights.paymentMethodTotals()).containsKeys("CARD", "UPI");
    assertThat(insights.paymentMethodTotals().get("CARD")).isEqualByComparingTo("2500.00");
  }

  @Test
  void assistantRejectsBlankQuestions() {
    assertThatThrownBy(() -> service.answerQuestion("   "))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1–500");
  }

  @Test
  void assistantAnswersTodayRevenueFromDatabaseQuery() {
    when(repository.countByMerchantId(MID)).thenReturn(4L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(MID, "SUCCESS")).thenReturn(2L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(MID, "FAILED")).thenReturn(1L);
    when(repository.sumAmountByMerchantAndStatus(MID, "SUCCESS")).thenReturn(new BigDecimal("3700.00"));
    when(repository.sumAmountByMerchantStatusAndTimeRange(eq(MID), eq("SUCCESS"), any(), any()))
        .thenReturn(new BigDecimal("1200.00"));

    AssistantResponse response = service.answerQuestion("How much did I receive today?");

    assertThat(response.mode()).isEqualTo("RULE_BASED_BASELINE");
    assertThat(response.answer()).contains("₹1200.00");
  }

  @Test
  void rejectsInvertedDateRange() {
    LocalDate from = LocalDate.now();
    LocalDate to = LocalDate.now().minusDays(3);

    assertThatThrownBy(() -> service.transactions(MID, null, null, null, null, null, from, to))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("cannot be after");
  }
}
