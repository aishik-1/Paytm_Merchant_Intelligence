package com.example.merchantintelligence.service;

import com.example.merchantintelligence.model.GatewayConnection;
import com.example.merchantintelligence.model.Transaction;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Connects to Razorpay's official Payments REST API ({@code GET /v1/payments}) using the
 * merchant's Key ID and Key Secret (Test or Live mode) to retrieve real transaction IDs.
 */
@Component
public class RazorpayGatewayClient implements PaymentGatewayClient {

  private static final String RAZORPAY_PAYMENTS_URL = "https://api.razorpay.com/v1/payments";
  private static final int PAGE_SIZE = 100;
  private static final int MAX_RECORDS = 500;
  private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public RazorpayGatewayClient(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();
  }

  @Override
  public String providerCode() {
    return "RAZORPAY";
  }

  @Override
  public List<Transaction> fetchTransactions(GatewayConnection connection, String decryptedSecret) {
    String keyId = connection.getMerchantId();
    if (keyId == null || keyId.isBlank() || decryptedSecret == null || decryptedSecret.isBlank()) {
      throw new IllegalArgumentException("Razorpay Key ID and Key Secret are required.");
    }

    String credentials = keyId.trim() + ":" + decryptedSecret.trim();
    String basicAuth = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    List<Transaction> allFetched = new ArrayList<>();

    try {
      for (int skip = 0; skip < MAX_RECORDS; skip += PAGE_SIZE) {
        String pageUrl = RAZORPAY_PAYMENTS_URL + "?count=" + PAGE_SIZE + "&skip=" + skip;
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(pageUrl))
            .timeout(Duration.ofSeconds(15))
            .header("Authorization", "Basic " + basicAuth)
            .header("Accept", "application/json")
            .GET()
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 401 || response.statusCode() == 403) {
          throw new IllegalArgumentException(
              "Razorpay rejected these API credentials (HTTP " + response.statusCode()
                  + "). Check Key ID and Secret.");
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
          throw new IllegalStateException("Razorpay API returned HTTP " + response.statusCode());
        }

        List<Transaction> page = parsePaymentsResponse(keyId.trim(), response.body());
        allFetched.addAll(page);
        if (page.size() < PAGE_SIZE) {
          break;
        }
      }
      return allFetched;
    } catch (IllegalArgumentException | IllegalStateException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to contact Razorpay API: " + ex.getMessage(), ex);
    }
  }

  List<Transaction> parsePaymentsResponse(String merchantId, String jsonBody) throws Exception {
    JsonNode root = objectMapper.readTree(jsonBody);
    JsonNode items = root.path("items");
    List<Transaction> mapped = new ArrayList<>();
    if (!items.isArray()) {
      return mapped;
    }

    for (JsonNode item : items) {
      String paymentId = item.path("id").asText("");
      if (paymentId.isBlank()) {
        continue;
      }

      BigDecimal amount = paiseToRupees(item.path("amount").asLong(0));
      BigDecimal fee = item.path("fee").isNumber()
          ? paiseToRupees(item.path("fee").asLong(0))
          : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

      String rawStatus = item.path("status").asText("created").toLowerCase(Locale.ROOT);
      String status = switch (rawStatus) {
        case "captured", "authorized" -> "SUCCESS";
        case "failed" -> "FAILED";
        default -> "PENDING";
      };

      String rawMethod = item.path("method").asText("upi").toUpperCase(Locale.ROOT);
      String method = switch (rawMethod) {
        case "UPI", "CARD", "WALLET", "NETBANKING" -> rawMethod;
        default -> "CARD";
      };

      String channel = resolveChannel(item, method);
      String customer = resolveCustomer(item);
      String failureReason = "FAILED".equals(status) ? resolveFailureReason(item) : null;

      long createdEpoch = item.path("created_at").asLong(Instant.now().getEpochSecond());
      LocalDateTime txTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(createdEpoch), IST);

      BigDecimal settledAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      String settlementStatus = "NOT_APPLICABLE";
      LocalDateTime settledAt = null;
      String batchId = null;

      if ("SUCCESS".equals(status)) {
        if ("captured".equals(rawStatus)) {
          settledAmount = amount.subtract(fee).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
          settlementStatus = "SETTLED";
          settledAt = txTime.plusDays(1);
          batchId = "RZP-" + txTime.toLocalDate().toString().replace("-", "");
        } else {
          settlementStatus = "PENDING_SETTLEMENT";
        }
      }

      mapped.add(new Transaction(
          merchantId,
          paymentId,
          customer,
          method,
          channel,
          amount,
          fee,
          settledAmount,
          status,
          failureReason,
          settlementStatus,
          batchId,
          txTime,
          settledAt
      ));
    }
    return mapped;
  }

  private BigDecimal paiseToRupees(long paise) {
    return BigDecimal.valueOf(paise)
        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
  }

  private String resolveChannel(JsonNode item, String method) {
    String wallet = item.path("wallet").asText("");
    if ("WALLET".equals(method) && !wallet.isBlank()) {
      return wallet.toUpperCase(Locale.ROOT) + "_WALLET";
    }
    String vpa = item.path("vpa").asText("");
    if ("UPI".equals(method) && vpa.toLowerCase(Locale.ROOT).contains("paytm")) {
      return "PAYTM_UPI";
    }
    return "RAZORPAY_" + method;
  }

  private String resolveCustomer(JsonNode item) {
    String vpa = item.path("vpa").asText("");
    if (!vpa.isBlank()) {
      return vpa;
    }
    String email = item.path("email").asText("");
    if (!email.isBlank() && !"void@razorpay.com".equalsIgnoreCase(email)) {
      return email;
    }
    String contact = item.path("contact").asText("");
    return contact.isBlank() ? "Razorpay Customer" : contact;
  }

  private String resolveFailureReason(JsonNode item) {
    String reason = item.path("error_reason").asText("");
    if (!reason.isBlank()) {
      return reason.toUpperCase(Locale.ROOT);
    }
    String code = item.path("error_code").asText("");
    return code.isBlank() ? "GATEWAY_DECLINED" : code.toUpperCase(Locale.ROOT);
  }
}
