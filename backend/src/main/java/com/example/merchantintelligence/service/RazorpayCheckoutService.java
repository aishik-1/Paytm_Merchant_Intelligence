package com.example.merchantintelligence.service;

import com.example.merchantintelligence.dto.CreateOrderRequest;
import com.example.merchantintelligence.dto.CreateOrderResponse;
import com.example.merchantintelligence.dto.TransactionResponse;
import com.example.merchantintelligence.dto.VerifyPaymentRequest;
import com.example.merchantintelligence.dto.VerifyPaymentResponse;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.TransactionRepository;
import com.example.merchantintelligence.service.RazorpayOrderClient.RazorpayOrderResult;
import com.example.merchantintelligence.service.RazorpayOrderClient.RazorpayPaymentSummary;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;

/**
 * Orchestrates Razorpay Standard Web Checkout order creation, HMAC-SHA256 signature verification,
 * and live ledger persistence.
 */
@Service
public class RazorpayCheckoutService {

  private static final int MIN_ORDER_PAISE = 100;

  private final String keyId;
  private final String keySecret;
  private final RazorpayOrderClient orderClient;
  private final TransactionRepository txRepo;
  private final LivePaymentStreamService streamService;

  public RazorpayCheckoutService(
      @Value("${app.razorpay.key-id:}") String keyId,
      @Value("${app.razorpay.key-secret:}") String keySecret,
      RazorpayOrderClient orderClient,
      TransactionRepository txRepo,
      LivePaymentStreamService streamService) {
    this.keyId = keyId == null ? "" : keyId.trim();
    this.keySecret = keySecret == null ? "" : keySecret.trim();
    this.orderClient = orderClient;
    this.txRepo = txRepo;
    this.streamService = streamService;
  }

  public CreateOrderResponse createOrder(CreateOrderRequest request) {
    if (request == null || request.amount() == null || request.amount() < MIN_ORDER_PAISE) {
      throw new IllegalArgumentException("Minimum order amount is 100 paise (₹1.00).");
    }
    requireConfiguredCredentials();

    String currency = (request.currency() == null || request.currency().isBlank())
        ? "INR"
        : request.currency().trim().toUpperCase(Locale.ROOT);
    String receipt = (request.receipt() == null || request.receipt().isBlank())
        ? "rcpt_" + System.currentTimeMillis()
        : request.receipt().trim();

    RazorpayOrderResult order = orderClient.createOrder(
        request.amount(), currency, receipt, keyId, keySecret);

    return new CreateOrderResponse(order.orderId(), order.amountPaise(), order.currency(), keyId);
  }

  public VerifyPaymentResponse verifyPayment(String merchantId, VerifyPaymentRequest request) {
    if (request == null
        || isBlank(request.razorpay_payment_id())
        || isBlank(request.razorpay_order_id())
        || isBlank(request.razorpay_signature())) {
      throw new IllegalArgumentException(
          "razorpay_payment_id, razorpay_order_id, and razorpay_signature are required.");
    }
    requireConfiguredCredentials();

    String paymentId = request.razorpay_payment_id().trim();
    String orderId = request.razorpay_order_id().trim();
    String providedSignature = request.razorpay_signature().trim();

    String expectedSignature = computeHmacSha256Hex(orderId + "|" + paymentId, keySecret);
    boolean matches = MessageDigest.isEqual(
        expectedSignature.getBytes(StandardCharsets.UTF_8),
        providedSignature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)
    );

    if (!matches) {
      throw new IllegalArgumentException("Invalid Razorpay payment signature. Payment not verified.");
    }

    String effectiveMerchant = isBlank(merchantId)
        ? Transaction.DEFAULT_DEMO_MERCHANT_ID
        : merchantId.trim();

    TransactionResponse txDto = recordVerifiedTransaction(effectiveMerchant, paymentId, request.amount());
    return new VerifyPaymentResponse(
        true,
        "PAID",
        paymentId,
        orderId,
        "Payment signature verified via HMAC-SHA256.",
        txDto
    );
  }

  public String computeHmacSha256Hex(String payload, String secret) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      SecretKeySpec secretKey = new SecretKeySpec(
          secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
      mac.init(secretKey);
      byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(rawHmac.length * 2);
      for (byte b : rawHmac) {
        hex.append(String.format("%02x", b));
      }
      return hex.toString();
    } catch (Exception ex) {
      throw new IllegalStateException("HMAC-SHA256 signature calculation failed.", ex);
    }
  }

  private TransactionResponse recordVerifiedTransaction(
      String merchantId, String paymentId, Integer fallbackAmountPaise) {
    if (txRepo.existsByReferenceId(paymentId)) {
      return txRepo.findByMerchantIdOrderByTransactionTimeDesc(merchantId).stream()
          .filter(t -> paymentId.equals(t.getReferenceId()))
          .findFirst()
          .map(TransactionResponse::from)
          .orElse(null);
    }

    Optional<RazorpayPaymentSummary> remote = orderClient.fetchPaymentDetails(paymentId, keyId, keySecret);

    int amountPaise = remote.map(RazorpayPaymentSummary::amountPaise)
        .filter(v -> v > 0)
        .orElse(fallbackAmountPaise != null && fallbackAmountPaise >= MIN_ORDER_PAISE ? fallbackAmountPaise : 100);
    int feePaise = remote.map(RazorpayPaymentSummary::feePaise).orElse(0);
    String method = remote.map(RazorpayPaymentSummary::method).orElse("UPI");
    String channel = remote.map(RazorpayPaymentSummary::channel).orElse("RAZORPAY_CHECKOUT");
    String customer = remote.map(RazorpayPaymentSummary::customerLabel).orElse("Razorpay Checkout");

    BigDecimal amount = paiseToRupees(amountPaise);
    BigDecimal fee = paiseToRupees(feePaise);

    Transaction saved = txRepo.save(new Transaction(
        merchantId,
        paymentId,
        customer,
        method,
        channel,
        amount,
        fee,
        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
        "SUCCESS",
        null,
        "PENDING_SETTLEMENT",
        null,
        LocalDateTime.now(),
        null
    ));

    TransactionResponse dto = TransactionResponse.from(saved);
    streamService.publishPayment(merchantId, dto);
    return dto;
  }

  private void requireConfiguredCredentials() {
    if (keyId.isBlank() || keySecret.isBlank()) {
      throw new BadCredentialsException(
          "Razorpay API credentials (RAZORPAY_KEY_ID / RAZORPAY_KEY_SECRET) are not configured on the server.");
    }
  }

  private BigDecimal paiseToRupees(int paise) {
    return BigDecimal.valueOf(paise)
        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
