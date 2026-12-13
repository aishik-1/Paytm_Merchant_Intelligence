package com.example.merchantintelligence.service;

import java.util.Optional;

/**
 * Abstraction for calling an LLM provider with backend-grounded context.
 */
public interface LlmClient {

  boolean isConfigured();

  Optional<String> generateGroundedAnswer(String systemPrompt, String userPrompt);
}
