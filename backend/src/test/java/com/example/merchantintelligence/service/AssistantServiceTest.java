package com.example.merchantintelligence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.merchantintelligence.dto.AssistantResponse;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AssistantServiceTest {

  @Mock
  private TransactionRepository repository;

  @Mock
  private LlmClient llmClient;

  private AssistantService assistantService;

  @BeforeEach
  void setUp() {
    MerchantService merchantService = new MerchantService(repository);
    AnalyticsService analyticsService = new AnalyticsService(repository);
    ReconciliationService reconciliationService = new ReconciliationService(repository);

    assistantService = new AssistantService(
        repository,
        merchantService,
        analyticsService,
        reconciliationService,
        llmClient,
        new ObjectMapper().findAndRegisterModules()
    );

    LocalDate today = LocalDate.now();
    LocalDateTime todayTx = today.atTime(13, 15);
    LocalDateTime bestDayTx = today.minusDays(4).atTime(19, 30);

    List<Transaction> all = List.of(
        new Transaction(
            "PMI-1", "Aarav Traders", "UPI", "PAYTM_UPI_QR",
            new BigDecimal("14500.00"), BigDecimal.ZERO, new BigDecimal("14500.00"),
            "SUCCESS", null, "PENDING_SETTLEMENT", null, todayTx, null
        ),
        new Transaction(
            "PMI-2", "Neha Boutique", "CARD", "CREDIT_CARD",
            new BigDecimal("24500.00"), new BigDecimal("453.25"), new BigDecimal("24000.00"),
            "SUCCESS", null, "DISCREPANCY", "SET-1", bestDayTx, bestDayTx.plusDays(1)
        ),
        new Transaction(
            "PMI-3", "Rohan Electronics", "CARD", "CREDIT_CARD",
            new BigDecimal("1200.00"), BigDecimal.ZERO, BigDecimal.ZERO,
            "FAILED", "BANK_TIMEOUT", "NOT_APPLICABLE", null, todayTx.minusHours(1), null
        )
    );

    String mid = Transaction.DEFAULT_DEMO_MERCHANT_ID;
    when(repository.findByMerchantIdOrderByTransactionTimeDesc(mid)).thenReturn(all);
    when(repository.findByMerchantIdAndStatusIgnoreCaseOrderByTransactionTimeDesc(mid, "SUCCESS"))
        .thenReturn(List.of(all.get(0), all.get(1)));
    when(repository.countByMerchantId(mid)).thenReturn(3L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(mid, "SUCCESS")).thenReturn(2L);
    when(repository.countByMerchantIdAndStatusIgnoreCase(mid, "FAILED")).thenReturn(1L);
    when(repository.sumAmountByMerchantAndStatus(mid, "SUCCESS"))
        .thenReturn(new BigDecimal("39000.00"));
    when(repository.summarizeSuccessfulByMerchantAndPaymentMethod(mid)).thenReturn(List.of(
        new Object[]{"CARD", new BigDecimal("24500.00"), 1L},
        new Object[]{"UPI", new BigDecimal("14500.00"), 1L}
    ));
    when(repository.sumAmountByMerchantStatusAndTimeRange(eq(mid), eq("SUCCESS"), any(), any()))
        .thenReturn(new BigDecimal("14500.00"));
    when(repository.countByMerchantStatusAndTimeRange(eq(mid), eq("SUCCESS"), any(), any()))
        .thenReturn(1L);
    when(repository.countByMerchantStatusAndTimeRange(eq(mid), eq("FAILED"), any(), any()))
        .thenReturn(1L);
  }

  @Test
  void answersHighestDayAndMonthlyPerformanceDeterministicallyWhenNoLlmConfigured() {
    when(llmClient.isConfigured()).thenReturn(false);

    String bestDate = LocalDate.now().minusDays(4).toString();
    AssistantResponse highest = assistantService.ask("Which day had the highest transaction value?");
    assertThat(highest.mode()).isEqualTo("DETERMINISTIC_VERIFIED");
    assertThat(highest.answer()).contains(bestDate).contains("₹24500.00");

    AssistantResponse monthly = assistantService.ask("Summarise my monthly performance.");
    assertThat(monthly.answer()).contains("₹39000").contains("CARD");
  }

  @Test
  void usesLlmGroundedModeWhenConfiguredAndFallsBackOnFailure() {
    when(llmClient.isConfigured()).thenReturn(true);
    when(llmClient.generateGroundedAnswer(anyString(), anyString()))
        .thenReturn(Optional.of("You received ₹14500.00 today across 1 successful payment."));

    AssistantResponse grounded = assistantService.ask("How much money did I receive today?");
    assertThat(grounded.mode()).isEqualTo("LLM_GROUNDED");
    assertThat(grounded.answer()).contains("₹14500.00");
    assertThat(grounded.verifiedFacts()).isNotEmpty();

    when(llmClient.generateGroundedAnswer(anyString(), anyString()))
        .thenReturn(Optional.empty());
    AssistantResponse fallback = assistantService.ask("How many transactions failed this week?");
    assertThat(fallback.mode()).isEqualTo("DETERMINISTIC_VERIFIED");
    assertThat(fallback.answer()).contains("1 transactions failed");
  }
}
