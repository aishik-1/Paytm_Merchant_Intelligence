package com.example.merchantintelligence.service;

import java.util.Optional;

/**
 * HTTP client contract for Razorpay Standard Checkout order creation and payment lookup.
 */
public interface RazorpayOrderClient {

  RazorpayOrderResult createOrder(
      int amountPaise, String currency, String receipt, String keyId, String keySecret);

  Optional<RazorpayPaymentSummary> fetchPaymentDetails(
      String paymentId, String keyId, String keySecret);

  record RazorpayOrderResult(String orderId, int amountPaise, String currency) {
  }

  record RazorpayPaymentSummary(
      String paymentId,
      int amountPaise,
      int feePaise,
      String method,
      String channel,
      String customerLabel
  ) {
  }
}
