package com.example.merchantintelligence.service;

import com.example.merchantintelligence.exception.RazorpayApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

/**
 * Calls Razorpay's Orders &amp; Payments REST APIs using HTTP Basic Auth with environment credentials.
 */
@Component
public class HttpRazorpayOrderClient implements RazorpayOrderClient {

  private static final String ORDERS_URL = "https://api.razorpay.com/v1/orders";
  private static final String PAYMENT_URL_PREFIX = "https://api.razorpay.com/v1/payments/";

  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public HttpRazorpayOrderClient(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();
  }

  @Override
  public RazorpayOrderResult createOrder(
      int amountPaise, String currency, String receipt, String keyId, String keySecret) {
    try {
      String bodyJson = objectMapper.writeValueAsString(Map.of(
          "amount", amountPaise,
          "currency", currency,
          "receipt", receipt
      ));

      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(ORDERS_URL))
          .timeout(Duration.ofSeconds(15))
          .header("Authorization", "Basic " + encodeBasic(keyId, keySecret))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(bodyJson))
          .build();

      HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

      if (response.statusCode() == 401 || response.statusCode() == 403) {
        throw new BadCredentialsException("Razorpay authentication failed (HTTP " + response.statusCode() + ").");
      }
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new RazorpayApiException("Razorpay Orders API error (HTTP " + response.statusCode() + ").");
      }

      JsonNode json = objectMapper.readTree(response.body());
      String orderId = json.path("id").asText("");
      if (orderId.isBlank()) {
        throw new RazorpayApiException("Razorpay Orders API returned an empty order ID.");
      }

      return new RazorpayOrderResult(
          orderId,
          json.path("amount").asInt(amountPaise),
          json.path("currency").asText(currency)
      );
    } catch (BadCredentialsException | RazorpayApiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new RazorpayApiException("Failed to call Razorpay Orders API: " + ex.getMessage(), ex);
    }
  }

  @Override
  public Optional<RazorpayPaymentSummary> fetchPaymentDetails(
      String paymentId, String keyId, String keySecret) {
    try {
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(PAYMENT_URL_PREFIX + paymentId))
          .timeout(Duration.ofSeconds(10))
          .header("Authorization", "Basic " + encodeBasic(keyId, keySecret))
          .header("Accept", "application/json")
          .GET()
          .build();

      HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        return Optional.empty();
      }

      JsonNode item = objectMapper.readTree(response.body());
      int amountPaise = item.path("amount").asInt(0);
      int feePaise = item.path("fee").isNumber() ? item.path("fee").asInt(0) : 0;
      String rawMethod = item.path("method").asText("upi").toUpperCase(Locale.ROOT);
      String method = switch (rawMethod) {
        case "UPI", "CARD", "WALLET", "NETBANKING" -> rawMethod;
        default -> "CARD";
      };
      String vpa = item.path("vpa").asText("");
      String email = item.path("email").asText("");
      String contact = item.path("contact").asText("");
      String customer = !vpa.isBlank() ? vpa
          : (!email.isBlank() && !"void@razorpay.com".equalsIgnoreCase(email) ? email
          : (!contact.isBlank() ? contact : "Razorpay Checkout User"));
      String channel = "RAZORPAY_" + method;

      return Optional.of(new RazorpayPaymentSummary(
          paymentId, amountPaise, feePaise, method, channel, customer));
    } catch (Exception ex) {
      return Optional.empty();
    }
  }

  private String encodeBasic(String keyId, String keySecret) {
    String creds = keyId + ":" + keySecret;
    return Base64.getEncoder().encodeToString(creds.getBytes(StandardCharsets.UTF_8));
  }
}
