package com.example.merchantintelligence.service;

import com.example.merchantintelligence.dto.AssistantResponse;
import com.example.merchantintelligence.dto.DashboardResponse;
import com.example.merchantintelligence.dto.InsightsResponse;
import com.example.merchantintelligence.dto.ReconciliationResponse;
import com.example.merchantintelligence.dto.ReconciliationResponse.SettlementSummary;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse.ChannelReliability;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse.FailureReasonStat;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse.PeakActivity;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse.PeriodComparison;
import com.example.merchantintelligence.repository.TransactionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Grounded AI Merchant Assistant that builds exact financial metrics from backend queries
 * before optionally invoking an LLM for natural-language synthesis.
 */
@Service
public class AssistantService {

  private static final String STATUS_SUCCESS = "SUCCESS";
  private static final String STATUS_FAILED = "FAILED";
  private static final String MODE_DETERMINISTIC = "DETERMINISTIC_VERIFIED";
  private static final String MODE_LLM_GROUNDED = "LLM_GROUNDED";
  private static final String DISCLAIMER =
      "All financial figures come strictly from backend database queries for your active merchant workspace.";

  private static final String SYSTEM_PROMPT = """
      You are the Paytm Merchant Intelligence AI Assistant helping a small/medium merchant understand
      their payment mix, transactions, analytics, and reconciliation.
      STRICT RULES:
      1. Answer concisely in 2-4 sentences using ONLY the verified backend metrics provided in JSON.
      2. NEVER invent, guess, extrapolate, or alter any rupee amount, count, percentage, or date.
      3. Format Indian Rupee values with the ₹ symbol.
      4. If a requested detail is not present in the verified context, say so explicitly.
      """;

  private final TransactionRepository repo;
  private final MerchantService merchantService;
  private final AnalyticsService analyticsService;
  private final ReconciliationService reconciliationService;
  private final LlmClient llmClient;
  private final ObjectMapper objectMapper;

  public AssistantService(
      TransactionRepository repo,
      MerchantService merchantService,
      AnalyticsService analyticsService,
      ReconciliationService reconciliationService,
      LlmClient llmClient,
      ObjectMapper objectMapper) {
    this.repo = repo;
    this.merchantService = merchantService;
    this.analyticsService = analyticsService;
    this.reconciliationService = reconciliationService;
    this.llmClient = llmClient;
    this.objectMapper = objectMapper;
  }

  public AssistantResponse ask(String rawQuestion) {
    return ask(com.example.merchantintelligence.model.Transaction.DEFAULT_DEMO_MERCHANT_ID, rawQuestion);
  }

  public AssistantResponse ask(String merchantId, String rawQuestion) {
    String mid = (merchantId == null || merchantId.isBlank())
        ? com.example.merchantintelligence.model.Transaction.DEFAULT_DEMO_MERCHANT_ID
        : merchantId.trim();
    String question = rawQuestion == null ? "" : rawQuestion.trim();
    if (question.isBlank() || question.length() > 500) {
      throw new IllegalArgumentException("Question must contain 1–500 characters.");
    }

    VerifiedSnapshot snapshot = buildVerifiedSnapshot(mid);
    List<String> factsUsed = selectRelevantFacts(question, snapshot);

    if (llmClient.isConfigured()) {
      String contextJson = serializeContext(snapshot);
      String userPrompt = "Verified Backend Context:\n" + contextJson
          + "\n\nMerchant Question: " + question;
      Optional<String> llmReply = llmClient.generateGroundedAnswer(SYSTEM_PROMPT, userPrompt);
      if (llmReply.isPresent()) {
        return new AssistantResponse(llmReply.get(), MODE_LLM_GROUNDED, DISCLAIMER, factsUsed);
      }
    }

    String deterministicAnswer = answerDeterministically(question, snapshot);
    return new AssistantResponse(deterministicAnswer, MODE_DETERMINISTIC, DISCLAIMER, factsUsed);
  }

  private VerifiedSnapshot buildVerifiedSnapshot(String mid) {
    LocalDate today = LocalDate.now();
    LocalDateTime todayStart = today.atStartOfDay();
    LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
    LocalDateTime weekStart = today.minusDays(6).atStartOfDay();

    BigDecimal todaySuccessValue = safe(
        repo.sumAmountByMerchantStatusAndTimeRange(mid, STATUS_SUCCESS, todayStart, tomorrowStart));
    long todaySuccessCount =
        repo.countByMerchantStatusAndTimeRange(mid, STATUS_SUCCESS, todayStart, tomorrowStart);
    long todayFailedCount =
        repo.countByMerchantStatusAndTimeRange(mid, STATUS_FAILED, todayStart, tomorrowStart);

    BigDecimal weekSuccessValue = safe(
        repo.sumAmountByMerchantStatusAndTimeRange(mid, STATUS_SUCCESS, weekStart, tomorrowStart));
    long weekFailedCount =
        repo.countByMerchantStatusAndTimeRange(mid, STATUS_FAILED, weekStart, tomorrowStart);

    DashboardResponse dashboard = merchantService.dashboard(mid);
    InsightsResponse insights = merchantService.insights(mid);
    SmartAnalyticsResponse smart = analyticsService.getSmartAnalytics(mid);
    ReconciliationResponse recon = reconciliationService.getReconciliationReport(mid);

    return new VerifiedSnapshot(
        today.toString(),
        todaySuccessValue,
        todaySuccessCount,
        todayFailedCount,
        weekSuccessValue,
        weekFailedCount,
        dashboard,
        insights,
        smart,
        recon.summary()
    );
  }

  private String answerDeterministically(String question, VerifiedSnapshot s) {
    String q = question.toLowerCase(Locale.ROOT);

    if (q.contains("highest") || q.contains("best day") || q.contains("peak day") || q.contains("max")) {
      PeakActivity peak = s.smart().peakActivity();
      return String.format(
          "The highest successful transaction value was %s recorded on %s. "
              + "Across the dataset, your busiest day of week is %s and peak hour window is %s (%d transactions).",
          money(peak.highestDayVolume()),
          peak.highestDayDate(),
          peak.peakDayOfWeek(),
          peak.peakHourWindow(),
          peak.peakHourTransactions()
      );
    }

    if (q.contains("today")) {
      return String.format(
          "Today (%s), you received %s across %d successful transactions (with %d failed transactions today).",
          s.todayDate(),
          money(s.todaySuccessValue()),
          s.todaySuccessCount(),
          s.todayFailedCount()
      );
    }

    if (q.contains("fail") && (q.contains("week") || q.contains("7 day") || q.contains("recent"))) {
      String topReason = s.smart().topFailureReasons().isEmpty()
          ? "none"
          : s.smart().topFailureReasons().get(0).reason();
      return String.format(
          "Over the last 7 days, %d transactions failed (successful volume in the same window: %s). "
              + "Across all 90 days, %d transactions failed and the top failure driver is %s.",
          s.weekFailedCount(),
          money(s.weekSuccessValue()),
          s.dashboard().failedTransactions(),
          topReason
      );
    }

    if (q.contains("fail") || q.contains("issue") || q.contains("problem") || q.contains("reason")) {
      List<FailureReasonStat> reasons = s.smart().topFailureReasons();
      String topReason = reasons.isEmpty()
          ? "none"
          : reasons.get(0).reason() + " (" + reasons.get(0).count() + " txns, "
              + money(reasons.get(0).lostVolume()) + " at risk)";
      ChannelReliability worst = s.smart().channelReliability().isEmpty()
          ? null
          : s.smart().channelReliability().get(0);
      String worstChannel = worst == null
          ? "N/A"
          : worst.paymentChannel() + " (" + worst.failureRatePct() + "% failure rate)";
      return String.format(
          "There are %d failed transactions overall (out of %d total, %.1f%% success rate). "
              + "The leading failure cause is %s, and the highest-failure channel is %s.",
          s.dashboard().failedTransactions(),
          s.dashboard().totalTransactions(),
          s.dashboard().successRate(),
          topReason,
          worstChannel
      );
    }

    if (q.contains("month") || q.contains("summari") || q.contains("summary") || q.contains("performance")) {
      PeriodComparison monthly = s.smart().monthlyComparison();
      String direction = monthly.volumeChangePct() >= 0 ? "up" : "down";
      return String.format(
          "Monthly summary (last 30 days): successful volume is %s (%s %.1f%% vs previous 30 days' %s) "
              + "with a %.1f%% success rate. Leading payment method is %s, Paytm channels represent %.1f%% of volume, "
              + "and estimated monthly fee savings from shifting more mix to zero-MDR Paytm UPI is %s.",
          money(monthly.currentVolume()),
          direction,
          Math.abs(monthly.volumeChangePct()),
          money(monthly.previousVolume()),
          monthly.currentSuccessRate(),
          s.insights().topPaymentMethod(),
          s.smart().paymentMixEconomics().paytmChannelSharePct(),
          money(s.smart().paymentMixEconomics().estimatedMonthlyFeeSavingsIfShift())
      );
    }

    if (q.contains("reconcil") || q.contains("settle") || q.contains("discrepanc") || q.contains("unmatched")) {
      SettlementSummary r = s.reconciliation();
      return String.format(
          "Reconciliation summary: %d of %d successful transactions are settled (%.1f%%). "
              + "Expected net settlement is %s vs %s settled; %s is pending settlement, "
              + "%d records are unmatched (%s), and %d records have fee/settlement discrepancies totaling %s.",
          r.settledCount(),
          r.totalSuccessfulCount(),
          r.reconciledRatePct(),
          money(r.expectedNetAmount()),
          money(r.actualSettledAmount()),
          money(r.pendingSettlementAmount()),
          r.unmatchedCount(),
          money(r.unmatchedAmount()),
          r.discrepancyCount(),
          money(r.totalDiscrepancyGap())
      );
    }

    if (q.contains("method") || q.contains("channel") || q.contains("mix")
        || q.contains("upi") || q.contains("card") || q.contains("wallet")) {
      return String.format(
          "Your leading payment method is %s (%s). Overall UPI accounts for %.1f%% of successful volume "
              + "(Paytm channels: %.1f%%). Method totals: %s.",
          s.insights().topPaymentMethod(),
          money(s.insights().paymentMethodTotals().getOrDefault(s.insights().topPaymentMethod(), BigDecimal.ZERO)),
          s.smart().paymentMixEconomics().upiVolumeSharePct(),
          s.smart().paymentMixEconomics().paytmChannelSharePct(),
          formatMethodTotals(s.insights().paymentMethodTotals())
      );
    }

    if (q.contains("success rate")) {
      return String.format(
          "Your overall transaction success rate is %.1f%% (%d successful out of %d total; last 7 days: %.1f%%).",
          s.dashboard().successRate(),
          s.dashboard().successfulTransactions(),
          s.dashboard().totalTransactions(),
          s.smart().weeklyComparison().currentSuccessRate()
      );
    }

    if (q.contains("save") || q.contains("fee") || q.contains("recommend") || q.contains("grow")) {
      return String.format(
          "You paid %s in MDR fees over 90 days. Shifting 35%% of fee-bearing checkout volume to zero-MDR "
              + "Paytm UPI QR / Soundbox can save approximately %s/month.",
          money(s.smart().paymentMixEconomics().totalFeesPaid()),
          money(s.smart().paymentMixEconomics().estimatedMonthlyFeeSavingsIfShift())
      );
    }

    if (q.contains("total") || q.contains("received") || q.contains("revenue")) {
      return String.format(
          "Total successful transaction value in this 90-day dataset is %s across %d successful transactions "
              + "(%s received today).",
          money(s.dashboard().totalTransactionValue()),
          s.dashboard().successfulTransactions(),
          money(s.todaySuccessValue())
      );
    }

    return String.format(
        "Overview: %s total successful value (%d txns, %.1f%% success rate). "
            + "Try asking about today's receipts, highest revenue day, weekly failures, monthly summary, "
            + "best payment channel, fee savings, or reconciliation discrepancies.",
        money(s.dashboard().totalTransactionValue()),
        s.dashboard().totalTransactions(),
        s.dashboard().successRate()
    );
  }

  private List<String> selectRelevantFacts(String question, VerifiedSnapshot s) {
    List<String> facts = new ArrayList<>();
    String q = question.toLowerCase(Locale.ROOT);

    if (q.contains("today")) {
      facts.add("Today (" + s.todayDate() + ") successful receipts: " + money(s.todaySuccessValue())
          + " (" + s.todaySuccessCount() + " txns)");
    }
    if (q.contains("highest") || q.contains("best") || q.contains("peak")) {
      PeakActivity p = s.smart().peakActivity();
      facts.add("Highest day: " + p.highestDayDate() + " = " + money(p.highestDayVolume()));
    }
    if (q.contains("fail")) {
      facts.add("7-day failed txns: " + s.weekFailedCount()
          + " · 90-day failed txns: " + s.dashboard().failedTransactions());
    }
    if (q.contains("month") || q.contains("summari") || q.contains("summary")) {
      facts.add("30-day volume: " + money(s.smart().monthlyComparison().currentVolume())
          + " (" + s.smart().monthlyComparison().volumeChangePct() + "% vs prior 30d)");
    }
    if (q.contains("reconcil") || q.contains("settle") || q.contains("discrepanc")) {
      facts.add("Discrepancies: " + s.reconciliation().discrepancyCount()
          + " (" + money(s.reconciliation().totalDiscrepancyGap()) + " gap)");
      facts.add("Unmatched: " + s.reconciliation().unmatchedCount()
          + " (" + money(s.reconciliation().unmatchedAmount()) + ")");
    }
    if (facts.isEmpty()) {
      facts.add("90-day successful value: " + money(s.dashboard().totalTransactionValue()));
      facts.add("Success rate: " + s.dashboard().successRate() + "%");
      facts.add("Leading payment method: " + s.insights().topPaymentMethod());
    }
    return facts;
  }

  private String serializeContext(VerifiedSnapshot s) {
    Map<String, Object> ctx = new LinkedHashMap<>();
    ctx.put("todayDate", s.todayDate());
    ctx.put("todaySuccessfulValue", s.todaySuccessValue());
    ctx.put("todaySuccessfulCount", s.todaySuccessCount());
    ctx.put("todayFailedCount", s.todayFailedCount());
    ctx.put("last7DaysSuccessfulValue", s.weekSuccessValue());
    ctx.put("last7DaysFailedCount", s.weekFailedCount());
    ctx.put("dashboard", s.dashboard());
    ctx.put("insights", s.insights());
    ctx.put("weeklyComparison", s.smart().weeklyComparison());
    ctx.put("monthlyComparison", s.smart().monthlyComparison());
    ctx.put("peakActivity", s.smart().peakActivity());
    ctx.put("paymentMixEconomics", s.smart().paymentMixEconomics());
    ctx.put("topFailureReasons", s.smart().topFailureReasons());
    ctx.put("reconciliationSummary", s.reconciliation());

    try {
      return objectMapper.writeValueAsString(ctx);
    } catch (JsonProcessingException ex) {
      return ctx.toString();
    }
  }

  private String formatMethodTotals(Map<String, BigDecimal> totals) {
    return totals.entrySet().stream()
        .map(e -> e.getKey() + " " + money(e.getValue()))
        .reduce((a, b) -> a + ", " + b)
        .orElse("No data");
  }

  private BigDecimal safe(BigDecimal value) {
    return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value;
  }

  private String money(BigDecimal amount) {
    return "₹" + safe(amount).setScale(2, RoundingMode.HALF_UP);
  }

  private record VerifiedSnapshot(
      String todayDate,
      BigDecimal todaySuccessValue,
      long todaySuccessCount,
      long todayFailedCount,
      BigDecimal weekSuccessValue,
      long weekFailedCount,
      DashboardResponse dashboard,
      InsightsResponse insights,
      SmartAnalyticsResponse smart,
      SettlementSummary reconciliation
  ) {
  }
}
