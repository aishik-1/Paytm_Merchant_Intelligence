package com.example.merchantintelligence.exception;

/**
 * Raised when an upstream Razorpay API request fails unexpectedly (mapped to HTTP 500).
 */
public class RazorpayApiException extends RuntimeException {

  public RazorpayApiException(String message) {
    super(message);
  }

  public RazorpayApiException(String message, Throwable cause) {
    super(message, cause);
  }
}
