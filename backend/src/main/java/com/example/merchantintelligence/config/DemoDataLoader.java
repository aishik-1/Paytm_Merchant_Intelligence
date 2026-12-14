package com.example.merchantintelligence.config;

import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Seeds a deterministic 90-day synthetic merchant dataset covering payment mix,
 * failure patterns, and settlement reconciliation scenarios.
 */
@Configuration
public class DemoDataLoader {

  private static final int TOTAL_DEMO_RECORDS = 180;
  private static final DateTimeFormatter BATCH_DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE;

  private record ChannelSpec(String method, String channel, BigDecimal feeRate, int failureWeightPct) {
  }

  private static final List<ChannelSpec> CHANNELS = List.of(
      new ChannelSpec("UPI", "PAYTM_UPI_QR", BigDecimal.ZERO, 6),
      new ChannelSpec("UPI", "PAYTM_SOUNDBOX_UPI", BigDecimal.ZERO, 5),
      new ChannelSpec("UPI", "OTHER_UPI", BigDecimal.ZERO, 10),
      new ChannelSpec("WALLET", "PAYTM_WALLET", new BigDecimal("0.0085"), 9),
      new ChannelSpec("CARD", "CREDIT_CARD", new BigDecimal("0.0185"), 20),
      new ChannelSpec("CARD", "DEBIT_CARD", new BigDecimal("0.0090"), 16),
      new ChannelSpec("NETBANKING", "NETBANKING", new BigDecimal("0.0140"), 24)
  );

  private static final String[] CUSTOMERS = {
      "Aarav Traders", "Neha Boutique", "Rohan Electronics", "Priya Mart",
      "Kiran Pharmacy", "Vikram Hardware", "Ananya Cafe", "Suresh Textiles",
      "Meera Organics", "Kabir Stationery"
  };

  private static final int[] PEAK_HOURS = {10, 11, 12, 13, 13, 14, 17, 18, 19, 19, 20, 21};

  private static final String[] FAILURE_REASONS = {
      "BANK_TIMEOUT", "ISSUER_DECLINED", "INSUFFICIENT_FUNDS", "UPI_PIN_INVALID", "NETWORK_ERROR"
  };

  @Bean
  CommandLineRunner seed(TransactionRepository repo) {
    return args -> {
      if (repo.countByMerchantIdIsNull() > 0) {
        List<Transaction> unassigned = repo.findAll().stream()
            .filter(t -> t.getMerchantId() == null || Transaction.DEFAULT_DEMO_MERCHANT_ID.equals(t.getMerchantId()))
            .toList();
        unassigned.forEach(t -> t.setMerchantId(Transaction.DEFAULT_DEMO_MERCHANT_ID));
        repo.saveAll(unassigned);
      }

      long existingCount = repo.count();
      if (existingCount > 0 && repo.countBySettlementStatusIsNull() == 0) {
        return;
      }
      if (existingCount > 0) {
        // Upgrade legacy Phase-0 demo rows cleanly without touching non-demo data.
        List<Transaction> legacyDemo = repo.findAll().stream()
            .filter(t -> t.getReferenceId().startsWith("DEMO-") && t.getSettlementStatus() == null)
            .toList();
        if (!legacyDemo.isEmpty()) {
          repo.deleteAll(legacyDemo);
        } else {
          return;
        }
      }

      Random random = new Random(2026);
      LocalDate today = LocalDate.now();
      List<Transaction> batch = new ArrayList<>(TOTAL_DEMO_RECORDS);

      for (int i = 1; i <= TOTAL_DEMO_RECORDS; i++) {
        int daysAgo = pickDaysAgo(i, random);
        LocalDate txDate = today.minusDays(daysAgo);
        int hour = PEAK_HOURS[random.nextInt(PEAK_HOURS.length)];
        int minute = random.nextInt(60);
        LocalDateTime txTime = txDate.atTime(hour, minute);

        ChannelSpec spec = pickChannel(random);
        String customer = CUSTOMERS[random.nextInt(CUSTOMERS.length)];
        BigDecimal amount = BigDecimal.valueOf(120 + random.nextInt(4880)).setScale(2, RoundingMode.HALF_UP);

        String status = pickStatus(spec, random);
        String failureReason = "FAILED".equals(status)
            ? pickFailureReason(spec, random)
            : null;

        BigDecimal feeAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal settledAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        String settlementStatus = "NOT_APPLICABLE";
        String settlementBatchId = null;
        LocalDateTime settledAt = null;

        if ("SUCCESS".equals(status)) {
          feeAmount = amount.multiply(spec.feeRate()).setScale(2, RoundingMode.HALF_UP);
          BigDecimal expectedNet = amount.subtract(feeAmount).setScale(2, RoundingMode.HALF_UP);

          if (daysAgo == 0) {
            settlementStatus = "PENDING_SETTLEMENT";
          } else if (i % 37 == 0) {
            settlementStatus = "UNMATCHED";
          } else if (i % 43 == 0) {
            settlementStatus = "DISCREPANCY";
            BigDecimal shortFall = BigDecimal.valueOf(35 + random.nextInt(85)).setScale(2, RoundingMode.HALF_UP);
            settledAmount = expectedNet.subtract(shortFall).max(BigDecimal.ZERO);
            settledAt = txTime.plusDays(1).withHour(8).withMinute(0);
            settlementBatchId = "SET-" + txDate.plusDays(1).format(BATCH_DATE_FMT);
          } else {
            settlementStatus = "SETTLED";
            settledAmount = expectedNet;
            settledAt = txTime.plusDays(1).withHour(8).withMinute(0);
            settlementBatchId = "SET-" + txDate.plusDays(1).format(BATCH_DATE_FMT);
          }
        }

        batch.add(new Transaction(
            String.format("PMI-%04d", i),
            customer,
            spec.method(),
            spec.channel(),
            amount,
            feeAmount,
            settledAmount,
            status,
            failureReason,
            settlementStatus,
            settlementBatchId,
            txTime,
            settledAt
        ));
      }

      repo.saveAll(batch);
    };
  }

  private int pickDaysAgo(int index, Random random) {
    // Guarantee realistic today and this-week coverage for live dashboard & AI queries.
    if (index <= 10) {
      return 0;
    }
    if (index <= 34) {
      return 1 + random.nextInt(6);
    }
    if (index <= 85) {
      return 7 + random.nextInt(23);
    }
    return 30 + random.nextInt(60);
  }

  private ChannelSpec pickChannel(Random random) {
    int roll = random.nextInt(100);
    if (roll < 24) {
      return CHANNELS.get(0); // PAYTM_UPI_QR
    }
    if (roll < 42) {
      return CHANNELS.get(1); // PAYTM_SOUNDBOX_UPI
    }
    if (roll < 52) {
      return CHANNELS.get(2); // OTHER_UPI
    }
    if (roll < 68) {
      return CHANNELS.get(3); // PAYTM_WALLET
    }
    if (roll < 82) {
      return CHANNELS.get(4); // CREDIT_CARD
    }
    if (roll < 92) {
      return CHANNELS.get(5); // DEBIT_CARD
    }
    return CHANNELS.get(6);     // NETBANKING
  }

  private String pickStatus(ChannelSpec spec, Random random) {
    int roll = random.nextInt(100);
    if (roll < spec.failureWeightPct()) {
      return "FAILED";
    }
    if (roll < spec.failureWeightPct() + 5) {
      return "PENDING";
    }
    return "SUCCESS";
  }

  private String pickFailureReason(ChannelSpec spec, Random random) {
    if ("CARD".equals(spec.method())) {
      return random.nextBoolean() ? "ISSUER_DECLINED" : "BANK_TIMEOUT";
    }
    if ("NETBANKING".equals(spec.method())) {
      return "BANK_TIMEOUT";
    }
    return FAILURE_REASONS[random.nextInt(FAILURE_REASONS.length)];
  }
}
