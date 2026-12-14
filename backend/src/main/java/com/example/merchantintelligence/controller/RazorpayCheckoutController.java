package com.example.merchantintelligence.controller;

import com.example.merchantintelligence.dto.CreateOrderRequest;
import com.example.merchantintelligence.dto.CreateOrderResponse;
import com.example.merchantintelligence.dto.VerifyPaymentRequest;
import com.example.merchantintelligence.dto.VerifyPaymentResponse;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.security.JwtSessionService.AuthenticatedMerchant;
import com.example.merchantintelligence.service.AuthService;
import com.example.merchantintelligence.service.RazorpayCheckoutService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for Razorpay Standard Web Checkout ({@code POST /api/create-order}
 * and {@code POST /api/verify-payment}).
 */
@RestController
@RequestMapping("/api")
public class RazorpayCheckoutController {

  private final RazorpayCheckoutService checkoutService;
  private final AuthService authService;

  public RazorpayCheckoutController(
      RazorpayCheckoutService checkoutService,
      AuthService authService) {
    this.checkoutService = checkoutService;
    this.authService = authService;
  }

  @PostMapping("/create-order")
  public CreateOrderResponse createOrder(@Valid @RequestBody CreateOrderRequest request) {
    return checkoutService.createOrder(request);
  }

  @PostMapping("/verify-payment")
  public VerifyPaymentResponse verifyPayment(
      @AuthenticationPrincipal AuthenticatedMerchant principal,
      @Valid @RequestBody VerifyPaymentRequest request) {
    String merchantId = (principal == null || principal.subject() == null)
        ? Transaction.DEFAULT_DEMO_MERCHANT_ID
        : authService.getProfile(principal.subject()).activeMerchantId();
    return checkoutService.verifyPayment(merchantId, request);
  }
}
