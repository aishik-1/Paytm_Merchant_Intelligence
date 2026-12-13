package com.example.merchantintelligence.controller;

import com.example.merchantintelligence.dto.AssistantRequest;
import com.example.merchantintelligence.dto.AssistantResponse;
import com.example.merchantintelligence.dto.DailyMetricResponse;
import com.example.merchantintelligence.dto.DashboardResponse;
import com.example.merchantintelligence.dto.InsightsResponse;
import com.example.merchantintelligence.dto.PagedTransactionResponse;
import com.example.merchantintelligence.dto.PeriodMetricResponse;
import com.example.merchantintelligence.dto.ReconciliationResponse;
import com.example.merchantintelligence.dto.SmartAnalyticsResponse;
import com.example.merchantintelligence.dto.TransactionResponse;
import com.example.merchantintelligence.service.AnalyticsService;
import com.example.merchantintelligence.service.AssistantService;
import com.example.merchantintelligence.service.MerchantService;
import com.example.merchantintelligence.service.ReconciliationService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API endpoints for dashboard metrics, transactions, analytics, and the merchant assistant.
 */
@RestController
@RequestMapping("/api")
public class ApiController {

  private final MerchantService service;
  private final AnalyticsService analyticsService;
  private final ReconciliationService reconciliationService;
  private final AssistantService assistantService;

  public ApiController(
      MerchantService service,
      AnalyticsService analyticsService,
      ReconciliationService reconciliationService,
      AssistantService assistantService) {
    this.service = service;
    this.analyticsService = analyticsService;
    this.reconciliationService = reconciliationService;
    this.assistantService = assistantService;
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "UP");
  }

  @GetMapping("/dashboard")
  public DashboardResponse dashboard() {
    return service.dashboard();
  }

  @GetMapping("/transactions")
  public List<TransactionResponse> transactions(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String paymentMethod,
      @RequestParam(required = false) String paymentChannel,
      @RequestParam(required = false) String settlementStatus,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return service.transactions(status, paymentMethod, paymentChannel, settlementStatus, search, from, to);
  }

  @GetMapping("/transactions/search")
  public PagedTransactionResponse searchTransactions(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String paymentMethod,
      @RequestParam(required = false) String paymentChannel,
      @RequestParam(required = false) String settlementStatus,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    return service.searchTransactions(
        status, paymentMethod, paymentChannel, settlementStatus, search, from, to, page, size);
  }

  @GetMapping("/analytics/daily")
  public List<DailyMetricResponse> daily() {
    return service.daily();
  }

  @GetMapping("/analytics/period")
  public List<PeriodMetricResponse> periodAnalytics(
      @RequestParam(defaultValue = "daily") String granularity) {
    return service.periodAnalytics(granularity);
  }

  @GetMapping("/analytics/smart")
  public SmartAnalyticsResponse smartAnalytics() {
    return analyticsService.getSmartAnalytics();
  }

  @GetMapping("/reconciliation")
  public ReconciliationResponse reconciliation() {
    return reconciliationService.getReconciliationReport();
  }

  @GetMapping("/insights")
  public InsightsResponse insights() {
    return service.insights();
  }

  @PostMapping("/assistant")
  public AssistantResponse assistant(@Valid @RequestBody AssistantRequest request) {
    return assistantService.ask(request.question());
  }
}
