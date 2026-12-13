package com.example.merchantintelligence.dto;

import java.util.List;

/**
 * Response payload returned by the AI Merchant Assistant endpoint.
 */
public record AssistantResponse(
    String answer,
    String mode,
    String disclaimer,
    List<String> verifiedFacts
) {
  public AssistantResponse(String answer, String mode, String disclaimer) {
    this(answer, mode, disclaimer, List.of());
  }
}
