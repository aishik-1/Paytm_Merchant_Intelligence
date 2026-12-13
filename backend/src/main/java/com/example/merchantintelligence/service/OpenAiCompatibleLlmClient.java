package com.example.merchantintelligence.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Calls an OpenAI-compatible Chat Completions endpoint when {@code LLM_API_KEY} is configured.
 * Fails gracefully to empty {@link Optional} so the caller can fall back to deterministic answers.
 */
@Component
public class OpenAiCompatibleLlmClient implements LlmClient {

  private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

  private final String apiUrl;
  private final String apiKey;
  private final String model;
  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;

  public OpenAiCompatibleLlmClient(
      @Value("${app.llm.api-url:https://api.openai.com/v1/chat/completions}") String apiUrl,
      @Value("${app.llm.api-key:}") String apiKey,
      @Value("${app.llm.model:gpt-4o-mini}") String model,
      ObjectMapper objectMapper) {
    this.apiUrl = apiUrl;
    this.apiKey = apiKey == null ? "" : apiKey.trim();
    this.model = model;
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();
  }

  @Override
  public boolean isConfigured() {
    return !apiKey.isBlank() && !apiUrl.isBlank();
  }

  @Override
  public Optional<String> generateGroundedAnswer(String systemPrompt, String userPrompt) {
    if (!isConfigured()) {
      return Optional.empty();
    }

    try {
      Map<String, Object> payload = Map.of(
          "model", model,
          "temperature", 0.1,
          "max_tokens", 300,
          "messages", List.of(
              Map.of("role", "system", "content", systemPrompt),
              Map.of("role", "user", "content", userPrompt)
          )
      );

      String jsonBody = objectMapper.writeValueAsString(payload);
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(apiUrl))
          .timeout(Duration.ofSeconds(12))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + apiKey)
          .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
          .build();

      HttpResponse<String> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofString());

      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        log.warn("LLM provider returned non-2xx status: {}", response.statusCode());
        return Optional.empty();
      }

      JsonNode root = objectMapper.readTree(response.body());
      String content = root.path("choices").path(0).path("message").path("content").asText("");
      return content.isBlank() ? Optional.empty() : Optional.of(content.trim());
    } catch (Exception ex) {
      log.warn("LLM call failed, falling back to deterministic engine: {}", ex.getMessage());
      return Optional.empty();
    }
  }
}
