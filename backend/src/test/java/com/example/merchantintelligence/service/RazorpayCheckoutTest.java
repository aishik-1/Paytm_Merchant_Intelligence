package com.example.merchantintelligence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.merchantintelligence.dto.CreateOrderRequest;
import com.example.merchantintelligence.dto.CreateOrderResponse;
import com.example.merchantintelligence.dto.VerifyPaymentRequest;
import com.example.merchantintelligence.dto.VerifyPaymentResponse;
import com.example.merchantintelligence.exception.RazorpayApiException;
import com.example.merchantintelligence.model.MerchantUser;
import com.example.merchantintelligence.repository.MerchantUserRepository;
import com.example.merchantintelligence.repository.TransactionRepository;
import com.example.merchantintelligence.security.JwtSessionService;
import com.example.merchantintelligence.service.RazorpayOrderClient.RazorpayOrderResult;
import com.example.merchantintelligence.service.RazorpayOrderClient.RazorpayPaymentSummary;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RazorpayCheckoutTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private MerchantUserRepository userRepository;

  @Autowired
  private TransactionRepository txRepository;

  @Autowired
  private JwtSessionService jwtSessionService;

  @Autowired
  private RazorpayCheckoutService checkoutService;

  @MockitoBean
  private RazorpayOrderClient orderClient;

  private String authHeader;

  @BeforeEach
  void setUp() {
    LocalDateTime now = LocalDateTime.now();
    MerchantUser user = userRepository.findByGoogleSub("TEST-RZP-CHECKOUT-SUB")
        .orElseGet(() -> userRepository.save(new MerchantUser(
            "TEST-RZP-CHECKOUT-SUB",
            "checkout@test.local",
            "Checkout Merchant",
            null,
            "Metro Stores",
            "GOOGLE",
            now,
            now
        )));
    authHeader = "Bearer " + jwtSessionService.issueToken(user);
  }

  @Test
  void createOrderRejectsAmountUnder100PaiseAndHandlesAuthOrApiFailures() throws Exception {
    // Amount < 100 paise -> 400
    mockMvc.perform(post("/api/create-order")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"amount\":99,\"currency\":\"INR\"}"))
        .andExpect(status().isBadRequest());

    // Razorpay auth failure -> 401
    doThrow(new BadCredentialsException("Invalid Razorpay credentials"))
        .when(orderClient).createOrder(anyInt(), anyString(), anyString(), anyString(), anyString());

    mockMvc.perform(post("/api/create-order")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"amount\":50000,\"currency\":\"INR\"}"))
        .andExpect(status().isUnauthorized());

    // Razorpay upstream API failure -> 500
    doThrow(new RazorpayApiException("Razorpay gateway unavailable"))
        .when(orderClient).createOrder(anyInt(), anyString(), anyString(), anyString(), anyString());

    mockMvc.perform(post("/api/create-order")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"amount\":50000,\"currency\":\"INR\"}"))
        .andExpect(status().isInternalServerError());
  }

  @Test
  void createOrderReturnsOrderIdAndKeyIdWithoutSecret() throws Exception {
    when(orderClient.createOrder(anyInt(), anyString(), anyString(), anyString(), anyString()))
        .thenReturn(new RazorpayOrderResult("order_TestABC123", 49900, "INR"));

    mockMvc.perform(post("/api/create-order")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"amount\":49900,\"currency\":\"INR\",\"receipt\":\"rcpt_1\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order_id").value("order_TestABC123"))
        .andExpect(jsonPath("$.amount").value(49900))
        .andExpect(jsonPath("$.currency").value("INR"))
        .andExpect(jsonPath("$.key_id").value("rzp_test_unit_demo"));
  }

  @Test
  void verifyPaymentRejectsTamperedSignatureAndRecordsValidPayment() throws Exception {
    String orderId = "order_Verify123";
    String paymentId = "pay_Verify456";
    String validSig = checkoutService.computeHmacSha256Hex(
        orderId + "|" + paymentId, "unit_test_secret_key_only");

    // 1. Missing fields -> 400
    mockMvc.perform(post("/api/verify-payment")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"razorpay_payment_id\":\"pay_only\"}"))
        .andExpect(status().isBadRequest());

    // 2. Signature mismatch -> 400 and NOT persisted
    mockMvc.perform(post("/api/verify-payment")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"razorpay_payment_id":"pay_Verify456","razorpay_order_id":"order_Verify123","razorpay_signature":"bad_sig"}
                """))
        .andExpect(status().isBadRequest());
    assertThat(txRepository.existsByReferenceId(paymentId)).isFalse();

    // 3. Valid HMAC-SHA256 signature -> 200 and recorded in DB
    when(orderClient.fetchPaymentDetails(anyString(), anyString(), anyString()))
        .thenReturn(Optional.of(new RazorpayPaymentSummary(
            paymentId, 49900, 998, "UPI", "RAZORPAY_UPI", "test@okaxis")));

    mockMvc.perform(post("/api/verify-payment")
            .header("Authorization", authHeader)
            .contentType(MediaType.APPLICATION_JSON)
            .content(String.format(
                "{\"razorpay_payment_id\":\"%s\",\"razorpay_order_id\":\"%s\",\"razorpay_signature\":\"%s\",\"amount\":49900}",
                paymentId, orderId, validSig)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.verified").value(true))
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.transaction.referenceId").value(paymentId))
        .andExpect(jsonPath("$.transaction.amount").value(499.0));

    assertThat(txRepository.existsByReferenceId(paymentId)).isTrue();
  }

  @Test
  void serviceRejectsBlankOrderRequest() {
    assertThatThrownBy(() -> checkoutService.createOrder(new CreateOrderRequest(50, "INR", "r1")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
