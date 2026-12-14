package com.example.merchantintelligence.service;

import com.example.merchantintelligence.model.GatewayConnection;
import com.example.merchantintelligence.model.Transaction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * Safe Paytm Business Sandbox connector that generates deterministic synthetic transactions
 * scoped to a merchant ID without connecting to live Paytm infrastructure.
 */
@Component
public class PaytmSandboxGatewayClient implements PaymentGatewayClient {

  private static final DateTimeFormatter BATCH_DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE;

  private record SandboxChannel(String method, String channel, BigDecimal feeRate, int failPct) {
  }

  private static final List<SandboxChannel> CHANNELS = List.of(
      new SandboxChannel("UPI", "PAYTM_UPI_QR", BigDecimal.ZERO, 6),
      new SandboxChannel("UPI", "PAYTM_SOUNDBOX_UPI", BigDecimal.ZERO, 5),
      new SandboxChannel("UPI", "GPAY_UPI", BigDecimal.ZERO, 8),
      new SandboxChannel("UPI", "PHONEPE_UPI", BigDecimal.ZERO, 9),
      new SandboxChannel("WALLET", "PAYTM_WALLET", new BigDecimal("0.0085"), 9),
      new SandboxChannel("CARD", "CREDIT_CARD", new BigDecimal("0.0185"), 18),
      new SandboxChannel("NETBANKING", "NETBANKING", new BigDecimal("0.0140"), 22)
  );

  private static final String[] CUSTOMERS = {
      "Ananya Store", "Rohan Cafe", "Meera Mart", "Kabir Electronics",
      "Suresh Textiles", "Neha Pharmacy", "Vikram Traders", "Priya Organics"
  };

  @Override
  public String providerCode() {
    return "PAYTM_SANDBOX";
  }

  @Override
  public List<Transaction> fetchTransactions(GatewayConnection connection, String decryptedSecret) {
    String merchantId = connection.getMerchantId();
    long seed = merchantId.hashCode() * 31L + 991L;
    Random random = new Random(seed);
    LocalDate today = LocalDate.now();
    List<Transaction> records = new ArrayList<>();

    for (int i = 1; i <= 35; i++) {
      int daysAgo = i <= 6 ? 0 : (i <= 18 ? 1 + random.nextInt(7) : 8 + random.nextInt(25));
      LocalDate txDate = today.minusDays(daysAgo);
      LocalDateTime txTime = txDate.atTime(10 + random.nextInt(11), random.nextInt(60));
      SandboxChannel ch = CHANNELS.get(random.nextInt(CHANNELS.size()));
      String customer = CUSTOMERS[random.nextInt(CUSTOMERS.length)];
      BigDecimal amount = BigDecimal.valueOf(150 + random.nextInt(4500)).setScale(2, RoundingMode.HALF_UP);

      int roll = random.nextInt(100);
      String status = roll < ch.failPct() ? "FAILED" : (roll < ch.failPct() + 4 ? "PENDING" : "SUCCESS");
      String failureReason = "FAILED".equals(status) ? "BANK_TIMEOUT" : null;

      BigDecimal fee = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      BigDecimal settled = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      String settlementStatus = "NOT_APPLICABLE";
      String batchId = null;
      LocalDateTime settledAt = null;

      if ("SUCCESS".equals(status)) {
        fee = amount.multiply(ch.feeRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal net = amount.subtract(fee).setScale(2, RoundingMode.HALF_UP);
        if (daysAgo == 0) {
          settlementStatus = "PENDING_SETTLEMENT";
        } else if (i % 19 == 0) {
          settlementStatus = "DISCREPANCY";
          settled = net.subtract(new BigDecimal("45.00")).max(BigDecimal.ZERO);
          batchId = "PTM-SET-" + txDate.plusDays(1).format(BATCH_DATE_FMT);
          settledAt = txTime.plusDays(1).withHour(8).withMinute(0);
        } else {
          settlementStatus = "SETTLED";
          settled = net;
          batchId = "PTM-SET-" + txDate.plusDays(1).format(BATCH_DATE_FMT);
          settledAt = txTime.plusDays(1).withHour(8).withMinute(0);
        }
      }

      String prefix = merchantId.replaceAll("[^A-Za-z0-9]", "");
      if (prefix.length() > 6) {
        prefix = prefix.substring(0, 6);
      }
      String refId = "PTM-" + prefix.toUpperCase() + "-" + String.format("%04d", i);

      records.add(new Transaction(
          merchantId,
          refId,
          customer,
          ch.method(),
          ch.channel(),
          amount,
          fee,
          settled,
          status,
          failureReason,
          settlementStatus,
          batchId,
          txTime,
          settledAt
      ));
    }

    return records;
  }
}
