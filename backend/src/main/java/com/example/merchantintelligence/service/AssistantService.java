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
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Trained AI Assistant grounded on verified backend database queries, supporting natural-language
 * analysis across merchant metrics, Sent vs. Received cash flows, counterparty lookups, and
 * monthly trends (via LLM when configured or a deterministic verified analytics engine).
 */
@Service
public class AssistantService {

  private static final String STATUS_SUCCESS = "SUCCESS";
  private static final String STATUS_FAILED = "FAILED";
  private static final String MODE_DETERMINISTIC = "DETERMINISTIC_VERIFIED";
  private static final String MODE_LLM_GROUNDED = "LLM_GROUNDED";
  private static final String DISCLAIMER =
      "All financial figures come strictly from backend database queries for your active workspace.";
  private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy");

  private static final Set<String> STOP_WORDS = Set.of(
      "how", "much", "did", "do", "does", "was", "were", "is", "are", "the", "a", "an",
      "i", "my", "me", "we", "our", "you", "your", "to", "from", "with", "for", "on",
      "in", "at", "of", "by", "and", "or", "pay", "paid", "spend", "spent", "send", "sent",
      "receive", "received", "transaction", "transactions", "txns", "txn", "payment",
      "payments", "money", "amount", "total", "show", "give", "tell", "list", "all",
      "what", "which", "who", "when", "about", "find", "check", "history", "between"
  );

  private static final String SYSTEM_PROMPT = """
      You are the Merchant & Personal Payments Intelligence Assistant helping users understand
      their Google Pay / Paytm / Bank statement PDFs, Razorpay payouts, payment mix, spending vs receipts,
      specific counterparties, and monthly trends.
      STRICT RULES:
      1. Answer concisely in 2-5 crisp sentences using ONLY the verified backend metrics provided in JSON.
      2. NEVER invent, guess, extrapolate, or alter any rupee amount, count, percentage, person, or date.
      3. Format Indian Rupee values with the ₹ symbol.
      4. When the user asks about a person, merchant, month, or Sent vs Received flow, cite exact verified numbers from counterpartySummary / cashFlowSummary / monthlyBreakdown.
      5. If a requested detail is absent from the verified JSON context, state that clearly.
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
    return ask(Transaction.DEFAULT_DEMO_MERCHANT_ID, rawQuestion);
  }

  public AssistantResponse ask(String merchantId, String rawQuestion) {
    String mid = (merchantId == null || merchantId.isBlank())
        ? Transaction.DEFAULT_DEMO_MERCHANT_ID
        : merchantId.trim();
    String question = rawQuestion == null ? "" : rawQuestion.trim();
    if (question.isBlank() || question.length() > 500) {
      throw new IllegalArgumentException("Question must contain 1–500 characters.");
    }

    VerifiedSnapshot snapshot = buildVerifiedSnapshot(mid);
    CounterpartyQueryResult counterpartyMatch = findMatchingCounterparties(question, snapshot.allTransactions());
    List<String> factsUsed = selectRelevantFacts(question, snapshot, counterpartyMatch);

    if (llmClient.isConfigured()) {
      String contextJson = serializeContext(snapshot, counterpartyMatch);
      String userPrompt = "Verified Backend Context:\n" + contextJson
          + "\n\nUser Question: " + question;
      Optional<String> llmReply = llmClient.generateGroundedAnswer(SYSTEM_PROMPT, userPrompt);
      if (llmReply.isPresent()) {
        return new AssistantResponse(llmReply.get(), MODE_LLM_GROUNDED, DISCLAIMER, factsUsed);
      }
    }

    String deterministicAnswer = answerDeterministically(question, snapshot, counterpartyMatch);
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
    List<Transaction> allTransactions = repo.findByMerchantIdOrderByTransactionTimeDesc(mid);

    CashFlowSummary cashFlow = buildCashFlowSummary(allTransactions);
    List<CounterpartyStat> topPaid = rankCounterparties(allTransactions, false, 5);
    List<CounterpartyStat> topReceived = rankCounterparties(allTransactions, true, 5);
    Map<YearMonth, MonthlyTotals> monthlyBreakdown = buildMonthlyBreakdown(allTransactions);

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
        recon.summary(),
        allTransactions,
        cashFlow,
        topPaid,
        topReceived,
        monthlyBreakdown
    );
  }

  private String answerDeterministically(
      String question, VerifiedSnapshot s, CounterpartyQueryResult counterpartyMatch) {
    if (s.dashboard().totalTransactions() == 0) {
      return "Your workspace currently has 0 transactions. Upload a Google Pay / Paytm / Bank PDF statement "
          + "(or sync Razorpay if admin) first, then ask me about spending, receipts, people/stores, or monthly trends.";
    }

    String q = question.toLowerCase(Locale.ROOT);

    // 1. Specific month query (e.g., "How much in October?", "Sep spending")
    Month askedMonth = detectMentionedMonth(q);
    if (askedMonth != null) {
      return answerForMonth(askedMonth, s);
    }

    // 2. Direct counterparty / store lookup when question names a person/shop (and isn't a generic KPI prompt)
    if (counterpartyMatch != null && !counterpartyMatch.matches().isEmpty()
        && !isGenericOverviewQuestion(q)) {
      return formatCounterpartyAnswer(counterpartyMatch);
    }

    // 3. Sent vs. Received / Spending vs. Income / Cash Flow
    if (q.contains("spend") || q.contains("spent") || q.contains("flow")
        || (q.contains("sent") && q.contains("receiv"))
        || q.contains("income") || q.contains("expense") || q.contains("balance")) {
      return formatCashFlowAnswer(s);
    }

    // 4. Top counterparties ("Who did I pay the most?", "Top merchants", "Who sent me most?")
    if (q.contains("who") || q.contains("merchant") || q.contains("person")
        || q.contains("people") || q.contains("shop") || q.contains("frequent")
        || (q.contains("top") && !q.contains("method") && !q.contains("reason"))) {
      return formatTopCounterpartiesAnswer(q, s);
    }

    // 5. Largest / smallest / average transaction
    if (q.contains("largest") || q.contains("biggest") || q.contains("average") || q.contains("avg")) {
      return formatTicketSizeAnswer(s);
    }

    // 6. Highest / Peak day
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

    // 7. Today's activity
    if (q.contains("today")) {
      return String.format(
          "Today (%s), you recorded %s across %d successful transactions (with %d failed transactions today).",
          s.todayDate(),
          money(s.todaySuccessValue()),
          s.todaySuccessCount(),
          s.todayFailedCount()
      );
    }

    // 8. Monthly breakdown or monthly performance summary
    if (q.contains("breakdown") || (q.contains("month") && !q.contains("summar") && !q.contains("performance"))) {
      return formatMonthlyBreakdownAnswer(s);
    }

    if (q.contains("fail") && (q.contains("week") || q.contains("7 day") || q.contains("recent"))) {
      String topReason = s.smart().topFailureReasons().isEmpty()
          ? "none"
          : s.smart().topFailureReasons().get(0).reason();
      return String.format(
          "Over the last 7 days, %d transactions failed (successful volume in the same window: %s). "
              + "Overall across the dataset, %d transactions failed and the top failure driver is %s.",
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
      String flowNote = s.cashFlow().hasSplitDirections()
          ? String.format(" Overall cash flow: %s sent vs %s received.",
              money(s.cashFlow().sentTotal()), money(s.cashFlow().receivedTotal()))
          : "";
      return String.format(
          "Overall summary: %s across %d successful transactions (last 30 days: %s, %s %.1f%% vs previous 30 days' %s) "
              + "with a %.1f%% success rate. Leading payment method is %s.%s",
          money(s.dashboard().totalTransactionValue()),
          s.dashboard().successfulTransactions(),
          money(monthly.currentVolume()),
          direction,
          Math.abs(monthly.volumeChangePct()),
          money(monthly.previousVolume()),
          s.dashboard().successRate(),
          s.insights().topPaymentMethod(),
          flowNote
      );
    }

    if (q.contains("reconcil") || q.contains("settle") || q.contains("discrepanc") || q.contains("unmatched")) {
      SettlementSummary r = s.reconciliation();
      return String.format(
          "Reconciliation summary: %d of %d successful transactions are settled (%.1f%%). "
              + "Expected net settlement is %s vs %s settled; %s is pending settlement, "
              + "%d records are unmatched (%s), and %d records have discrepancies totaling %s.",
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
          "Your leading payment method is %s (%s). Overall UPI accounts for %.1f%% of successful volume. "
              + "Channels: %s.",
          s.insights().topPaymentMethod(),
          money(s.insights().paymentMethodTotals().getOrDefault(s.insights().topPaymentMethod(), BigDecimal.ZERO)),
          s.smart().paymentMixEconomics().upiVolumeSharePct(),
          formatChannelBreakdown(s.smart().channelReliability())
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
          "Total MDR fees paid: %s. Shifting 35%% of fee-bearing non-UPI volume to zero-MDR UPI "
              + "can save approximately %s/month.",
          money(s.smart().paymentMixEconomics().totalFeesPaid()),
          money(s.smart().paymentMixEconomics().estimatedMonthlyFeeSavingsIfShift())
      );
    }

    if (q.contains("total") || q.contains("received") || q.contains("revenue")) {
      if (s.cashFlow().hasSplitDirections() && q.contains("received") && !q.contains("today")) {
        return formatCashFlowAnswer(s);
      }
      return String.format(
          "Total successful transaction value is %s across %d successful transactions (%s today).",
          money(s.dashboard().totalTransactionValue()),
          s.dashboard().successfulTransactions(),
          money(s.todaySuccessValue())
      );
    }

    return String.format(
        "Workspace overview (%s to %s): %s across %d transactions (%.1f%% success rate). "
            + "Ask me about spending vs receipts, a specific person or store (e.g. 'How much did I pay Dominos?'), "
            + "monthly breakdowns, top recipients, or largest transaction.",
        s.cashFlow().earliestDate(),
        s.cashFlow().latestDate(),
        money(s.dashboard().totalTransactionValue()),
        s.dashboard().totalTransactions(),
        s.dashboard().successRate()
    );
  }

  private String formatCashFlowAnswer(VerifiedSnapshot s) {
    CashFlowSummary cf = s.cashFlow();
    if (!cf.hasSplitDirections()) {
      return String.format(
          "Total volume across %d successful transactions (%s to %s) is %s (average %s per transaction).",
          s.dashboard().successfulTransactions(),
          cf.earliestDate(),
          cf.latestDate(),
          money(s.dashboard().totalTransactionValue()),
          money(cf.averageAmount())
      );
    }
    BigDecimal net = cf.receivedTotal().subtract(cf.sentTotal());
    String netSign = net.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "-";
    return String.format(
        "From %s to %s: you sent %s across %d outgoing payments and received %s across %d incoming payments "
            + "(net flow: %s%s). Average transaction size is %s.",
        cf.earliestDate(),
        cf.latestDate(),
        money(cf.sentTotal()),
        cf.sentCount(),
        money(cf.receivedTotal()),
        cf.receivedCount(),
        netSign,
        money(net.abs()),
        money(cf.averageAmount())
    );
  }

  private String formatTopCounterpartiesAnswer(String q, VerifiedSnapshot s) {
    boolean askSenders = q.contains("received") || q.contains("sent me") || q.contains("from");
    List<CounterpartyStat> targetList = askSenders && !s.topReceived().isEmpty()
        ? s.topReceived()
        : (s.topPaid().isEmpty() ? s.topReceived() : s.topPaid());

    if (targetList.isEmpty()) {
      return "No counterparty breakdown is available yet.";
    }

    String label = askSenders && !s.topReceived().isEmpty()
        ? "Top senders (Received from)"
        : (s.cashFlow().hasSplitDirections() ? "Top recipients (Paid to)" : "Top counterparties");
    String joined = targetList.stream()
        .map(c -> c.name() + " (" + money(c.totalAmount()) + " across " + c.count() + " txns)")
        .collect(Collectors.joining("; "));
    return label + ": " + joined + ".";
  }

  private String formatTicketSizeAnswer(VerifiedSnapshot s) {
    CashFlowSummary cf = s.cashFlow();
    if (cf.largestTransaction() == null) {
      return "No transactions recorded yet.";
    }
    Transaction maxTx = cf.largestTransaction();
    return String.format(
        "Your largest transaction was %s with %s on %s (%s). Across %d successful transactions, the average amount is %s.",
        money(maxTx.getAmount()),
        maxTx.getCustomerLabel(),
        maxTx.getTransactionTime().toLocalDate(),
        maxTx.getPaymentChannel(),
        s.dashboard().successfulTransactions(),
        money(cf.averageAmount())
    );
  }

  private String answerForMonth(Month month, VerifiedSnapshot s) {
    List<Map.Entry<YearMonth, MonthlyTotals>> matching = s.monthlyBreakdown().entrySet().stream()
        .filter(e -> e.getKey().getMonth() == month)
        .toList();
    if (matching.isEmpty()) {
      return String.format("No transactions found for %s in your workspace.", month.name());
    }
    return matching.stream()
        .map(e -> {
          MonthlyTotals t = e.getValue();
          if (s.cashFlow().hasSplitDirections()) {
            return String.format("%s: %d txns — Sent %s (%d txns), Received %s (%d txns)",
                e.getKey().format(MONTH_LABEL_FMT),
                t.totalCount(),
                money(t.sentTotal()), t.sentCount(),
                money(t.receivedTotal()), t.receivedCount());
          }
          return String.format("%s: %s across %d transactions",
              e.getKey().format(MONTH_LABEL_FMT), money(t.totalAmount()), t.totalCount());
        })
        .collect(Collectors.joining(" · "));
  }

  private String formatMonthlyBreakdownAnswer(VerifiedSnapshot s) {
    if (s.monthlyBreakdown().isEmpty()) {
      return "No monthly history is available yet.";
    }
    String lines = s.monthlyBreakdown().entrySet().stream()
        .map(e -> {
          MonthlyTotals t = e.getValue();
          if (s.cashFlow().hasSplitDirections()) {
            return String.format("%s (Sent %s, Received %s · %d txns)",
                e.getKey().format(MONTH_LABEL_FMT),
                money(t.sentTotal()), money(t.receivedTotal()), t.totalCount());
          }
          return String.format("%s (%s · %d txns)",
              e.getKey().format(MONTH_LABEL_FMT), money(t.totalAmount()), t.totalCount());
        })
        .collect(Collectors.joining("; "));
    return "Monthly breakdown: " + lines + ".";
  }

  private String formatCounterpartyAnswer(CounterpartyQueryResult match) {
    List<Transaction> rows = match.matches();
    BigDecimal sentTotal = BigDecimal.ZERO;
    BigDecimal receivedTotal = BigDecimal.ZERO;
    long sentCount = 0;
    long receivedCount = 0;
    for (Transaction t : rows) {
      if (!STATUS_SUCCESS.equalsIgnoreCase(t.getStatus())) {
        continue;
      }
      if (isSentChannel(t)) {
        sentTotal = sentTotal.add(safe(t.getAmount()));
        sentCount++;
      } else if (isReceivedChannel(t)) {
        receivedTotal = receivedTotal.add(safe(t.getAmount()));
        receivedCount++;
      } else {
        sentTotal = sentTotal.add(safe(t.getAmount()));
        sentCount++;
      }
    }
    Transaction latest = rows.get(0);
    if (sentCount > 0 && receivedCount > 0) {
      return String.format(
          "For \"%s\" (%d matching transactions): you paid %s (%d txns) and received %s (%d txns). Most recent: %s on %s.",
          match.queryTerm(), rows.size(),
          money(sentTotal), sentCount,
          money(receivedTotal), receivedCount,
          money(latest.getAmount()), latest.getTransactionTime().toLocalDate()
      );
    }
    if (receivedCount > 0) {
      return String.format(
          "Received %s across %d transactions matching \"%s\" (most recent: %s from %s on %s).",
          money(receivedTotal), receivedCount, match.queryTerm(),
          money(latest.getAmount()), latest.getCustomerLabel(), latest.getTransactionTime().toLocalDate()
      );
    }
    return String.format(
        "Paid %s across %d transactions matching \"%s\" (most recent: %s to %s on %s).",
        money(sentTotal), sentCount, match.queryTerm(),
        money(latest.getAmount()), latest.getCustomerLabel(), latest.getTransactionTime().toLocalDate()
    );
  }

  private CounterpartyQueryResult findMatchingCounterparties(String question, List<Transaction> all) {
    if (all.isEmpty()) {
      return null;
    }
    String cleaned = question.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s@._-]", " ");
    List<String> keywords = new ArrayList<>();
    for (String token : cleaned.split("\\s+")) {
      if (token.length() >= 3 && !STOP_WORDS.contains(token)) {
        keywords.add(token);
      }
    }
    if (keywords.isEmpty()) {
      return null;
    }

    for (String kw : keywords) {
      List<Transaction> matched = all.stream()
          .filter(t -> t.getCustomerLabel() != null
              && t.getCustomerLabel().toLowerCase(Locale.ROOT).contains(kw))
          .toList();
      if (!matched.isEmpty()) {
        return new CounterpartyQueryResult(kw, matched);
      }
    }
    return null;
  }

  private boolean isGenericOverviewQuestion(String q) {
    return q.contains("highest") || q.contains("month") || q.contains("summari")
        || q.contains("reconcil") || q.contains("discrepanc") || q.contains("success rate")
        || q.contains("channel") || q.contains("method") || q.contains("fail");
  }

  private Month detectMentionedMonth(String q) {
    if (q.contains("january") || q.matches(".*\\bjan\\b.*")) return Month.JANUARY;
    if (q.contains("february") || q.matches(".*\\bfeb\\b.*")) return Month.FEBRUARY;
    if (q.contains("march") || q.matches(".*\\bmar\\b.*")) return Month.MARCH;
    if (q.contains("april") || q.matches(".*\\bapr\\b.*")) return Month.APRIL;
    if (q.matches(".*\\bmay\\b.*")) return Month.MAY;
    if (q.contains("june") || q.matches(".*\\bjun\\b.*")) return Month.JUNE;
    if (q.contains("july") || q.matches(".*\\bjul\\b.*")) return Month.JULY;
    if (q.contains("august") || q.matches(".*\\baug\\b.*")) return Month.AUGUST;
    if (q.contains("september") || q.matches(".*\\bsep(t)?\\b.*")) return Month.SEPTEMBER;
    if (q.contains("october") || q.matches(".*\\boct\\b.*")) return Month.OCTOBER;
    if (q.contains("november") || q.matches(".*\\bnov\\b.*")) return Month.NOVEMBER;
    if (q.contains("december") || q.matches(".*\\bdec\\b.*")) return Month.DECEMBER;
    return null;
  }

  private CashFlowSummary buildCashFlowSummary(List<Transaction> all) {
    List<Transaction> successful = all.stream()
        .filter(t -> STATUS_SUCCESS.equalsIgnoreCase(t.getStatus()))
        .toList();
    if (successful.isEmpty()) {
      return new CashFlowSummary(false, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO, null, "N/A", "N/A");
    }

    BigDecimal sentTotal = BigDecimal.ZERO;
    BigDecimal receivedTotal = BigDecimal.ZERO;
    long sentCount = 0;
    long receivedCount = 0;
    boolean hasSplit = false;
    Transaction largest = successful.get(0);
    BigDecimal sum = BigDecimal.ZERO;

    LocalDate minDate = successful.get(0).getTransactionTime().toLocalDate();
    LocalDate maxDate = minDate;

    for (Transaction t : successful) {
      BigDecimal amt = safe(t.getAmount());
      sum = sum.add(amt);
      if (amt.compareTo(safe(largest.getAmount())) > 0) {
        largest = t;
      }
      LocalDate d = t.getTransactionTime().toLocalDate();
      if (d.isBefore(minDate)) minDate = d;
      if (d.isAfter(maxDate)) maxDate = d;

      if (isSentChannel(t)) {
        hasSplit = true;
        sentTotal = sentTotal.add(amt);
        sentCount++;
      } else if (isReceivedChannel(t)) {
        hasSplit = true;
        receivedTotal = receivedTotal.add(amt);
        receivedCount++;
      }
    }

    BigDecimal avg = sum.divide(BigDecimal.valueOf(successful.size()), 2, RoundingMode.HALF_UP);
    return new CashFlowSummary(
        hasSplit, sentTotal, sentCount, receivedTotal, receivedCount,
        avg, largest, minDate.toString(), maxDate.toString());
  }

  private List<CounterpartyStat> rankCounterparties(List<Transaction> all, boolean receivedOnly, int limit) {
    Map<String, List<Transaction>> grouped = all.stream()
        .filter(t -> STATUS_SUCCESS.equalsIgnoreCase(t.getStatus()))
        .filter(t -> receivedOnly ? isReceivedChannel(t) : !isReceivedChannel(t))
        .collect(Collectors.groupingBy(
            t -> t.getCustomerLabel() == null ? "Unknown" : t.getCustomerLabel().trim()));

    return grouped.entrySet().stream()
        .map(e -> new CounterpartyStat(
            e.getKey(),
            e.getValue().stream().map(t -> safe(t.getAmount())).reduce(BigDecimal.ZERO, BigDecimal::add),
            e.getValue().size()
        ))
        .sorted(Comparator.comparing(CounterpartyStat::totalAmount).reversed())
        .limit(limit)
        .toList();
  }

  private Map<YearMonth, MonthlyTotals> buildMonthlyBreakdown(List<Transaction> all) {
    Map<YearMonth, List<Transaction>> byMonth = all.stream()
        .filter(t -> STATUS_SUCCESS.equalsIgnoreCase(t.getStatus()))
        .collect(Collectors.groupingBy(
            t -> YearMonth.from(t.getTransactionTime()),
            TreeMap::new,
            Collectors.toList()
        ));

    Map<YearMonth, MonthlyTotals> result = new LinkedHashMap<>();
    for (Map.Entry<YearMonth, List<Transaction>> entry : byMonth.entrySet()) {
      BigDecimal total = BigDecimal.ZERO;
      BigDecimal sent = BigDecimal.ZERO;
      BigDecimal rec = BigDecimal.ZERO;
      long sentC = 0;
      long recC = 0;
      for (Transaction t : entry.getValue()) {
        BigDecimal amt = safe(t.getAmount());
        total = total.add(amt);
        if (isSentChannel(t)) {
          sent = sent.add(amt);
          sentC++;
        } else if (isReceivedChannel(t)) {
          rec = rec.add(amt);
          recC++;
        }
      }
      result.put(entry.getKey(), new MonthlyTotals(total, entry.getValue().size(), sent, sentC, rec, recC));
    }
    return result;
  }

  private boolean isSentChannel(Transaction t) {
    return t.getPaymentChannel() != null && t.getPaymentChannel().toUpperCase(Locale.ROOT).endsWith("_SENT");
  }

  private boolean isReceivedChannel(Transaction t) {
    return t.getPaymentChannel() != null && t.getPaymentChannel().toUpperCase(Locale.ROOT).endsWith("_RECEIVED");
  }

  private List<String> selectRelevantFacts(
      String question, VerifiedSnapshot s, CounterpartyQueryResult counterpartyMatch) {
    List<String> facts = new ArrayList<>();
    String q = question.toLowerCase(Locale.ROOT);

    if (counterpartyMatch != null && !counterpartyMatch.matches().isEmpty()) {
      BigDecimal sum = counterpartyMatch.matches().stream()
          .filter(t -> STATUS_SUCCESS.equalsIgnoreCase(t.getStatus()))
          .map(t -> safe(t.getAmount()))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      facts.add("Matched '" + counterpartyMatch.queryTerm() + "': "
          + counterpartyMatch.matches().size() + " txns (" + money(sum) + ")");
    }
    if (s.cashFlow().hasSplitDirections()
        && (q.contains("spend") || q.contains("spent") || q.contains("sent") || q.contains("receiv"))) {
      facts.add("Sent: " + money(s.cashFlow().sentTotal()) + " (" + s.cashFlow().sentCount() + " txns)");
      facts.add("Received: " + money(s.cashFlow().receivedTotal()) + " (" + s.cashFlow().receivedCount() + " txns)");
    }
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
          + " · Total failed txns: " + s.dashboard().failedTransactions());
    }
    if (q.contains("month") || q.contains("summari") || q.contains("summary")) {
      facts.add("Total volume: " + money(s.dashboard().totalTransactionValue())
          + " across " + s.dashboard().successfulTransactions() + " txns");
    }
    if (q.contains("reconcil") || q.contains("settle") || q.contains("discrepanc")) {
      facts.add("Discrepancies: " + s.reconciliation().discrepancyCount()
          + " (" + money(s.reconciliation().totalDiscrepancyGap()) + " gap)");
      facts.add("Unmatched: " + s.reconciliation().unmatchedCount()
          + " (" + money(s.reconciliation().unmatchedAmount()) + ")");
    }
    if (facts.isEmpty()) {
      facts.add("Total successful value: " + money(s.dashboard().totalTransactionValue()));
      facts.add("Success rate: " + s.dashboard().successRate() + "%");
      facts.add("Leading method: " + s.insights().topPaymentMethod());
    }
    return facts;
  }

  private String serializeContext(VerifiedSnapshot s, CounterpartyQueryResult counterpartyMatch) {
    Map<String, Object> ctx = new LinkedHashMap<>();
    ctx.put("todayDate", s.todayDate());
    ctx.put("todaySuccessfulValue", s.todaySuccessValue());
    ctx.put("todaySuccessfulCount", s.todaySuccessCount());
    ctx.put("todayFailedCount", s.todayFailedCount());
    ctx.put("last7DaysSuccessfulValue", s.weekSuccessValue());
    ctx.put("last7DaysFailedCount", s.weekFailedCount());
    ctx.put("dashboard", s.dashboard());
    ctx.put("insights", s.insights());
    ctx.put("cashFlowSummary", Map.of(
        "hasSentReceivedSplit", s.cashFlow().hasSplitDirections(),
        "sentTotal", s.cashFlow().sentTotal(),
        "sentCount", s.cashFlow().sentCount(),
        "receivedTotal", s.cashFlow().receivedTotal(),
        "receivedCount", s.cashFlow().receivedCount(),
        "averageAmount", s.cashFlow().averageAmount(),
        "dateRange", s.cashFlow().earliestDate() + " to " + s.cashFlow().latestDate()
    ));
    ctx.put("topRecipients", s.topPaid());
    ctx.put("topSenders", s.topReceived());
    ctx.put("monthlyBreakdown", s.monthlyBreakdown());
    if (counterpartyMatch != null && !counterpartyMatch.matches().isEmpty()) {
      ctx.put("matchedCounterparty", Map.of(
          "keyword", counterpartyMatch.queryTerm(),
          "count", counterpartyMatch.matches().size(),
          "recent", counterpartyMatch.matches().stream().limit(5)
              .map(t -> t.getTransactionTime().toLocalDate() + " | " + t.getCustomerLabel()
                  + " | " + money(t.getAmount()) + " | " + t.getPaymentChannel())
              .toList()
      ));
    }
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

  private String formatChannelBreakdown(List<ChannelReliability> channels) {
    if (channels == null || channels.isEmpty()) {
      return "No channels recorded";
    }
    return channels.stream()
        .limit(5)
        .map(c -> c.paymentChannel() + " " + money(c.successfulVolume()) + " (" + c.totalCount() + " txns)")
        .collect(Collectors.joining(", "));
  }

  private BigDecimal safe(BigDecimal value) {
    return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value;
  }

  private String money(BigDecimal amount) {
    return "₹" + safe(amount).setScale(2, RoundingMode.HALF_UP);
  }

  private record CounterpartyStat(String name, BigDecimal totalAmount, long count) {
  }

  private record CounterpartyQueryResult(String queryTerm, List<Transaction> matches) {
  }

  private record MonthlyTotals(
      BigDecimal totalAmount, long totalCount,
      BigDecimal sentTotal, long sentCount,
      BigDecimal receivedTotal, long receivedCount) {
  }

  private record CashFlowSummary(
      boolean hasSplitDirections,
      BigDecimal sentTotal,
      long sentCount,
      BigDecimal receivedTotal,
      long receivedCount,
      BigDecimal averageAmount,
      Transaction largestTransaction,
      String earliestDate,
      String latestDate) {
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
      SettlementSummary reconciliation,
      List<Transaction> allTransactions,
      CashFlowSummary cashFlow,
      List<CounterpartyStat> topPaid,
      List<CounterpartyStat> topReceived,
      Map<YearMonth, MonthlyTotals> monthlyBreakdown
  ) {
  }
}
