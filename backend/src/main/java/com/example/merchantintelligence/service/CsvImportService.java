package com.example.merchantintelligence.service;

import com.example.merchantintelligence.dto.SyncResultResponse;
import com.example.merchantintelligence.dto.TransactionResponse;
import com.example.merchantintelligence.model.MerchantUser;
import com.example.merchantintelligence.model.Transaction;
import com.example.merchantintelligence.repository.MerchantUserRepository;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Parses uploaded merchant CSV transaction/settlement statements, validates fields,
 * deduplicates by reference ID, and persists records under the active merchant ID.
 */
@Service
public class CsvImportService {

  private static final int MAX_CSV_ROWS = 500;
  private static final DateTimeFormatter BATCH_DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE;

  private final MerchantUserRepository userRepo;
  private final GatewayService gatewayService;
  private final LivePaymentStreamService streamService;

  public CsvImportService(
      MerchantUserRepository userRepo,
      GatewayService gatewayService,
      LivePaymentStreamService streamService) {
    this.userRepo = userRepo;
    this.gatewayService = gatewayService;
    this.streamService = streamService;
  }

  public SyncResultResponse importCsv(String ownerSub, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("Please select a non-empty CSV file.");
    }
    String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
    if (!filename.isBlank() && !filename.endsWith(".csv") && !filename.endsWith(".txt")) {
      throw new IllegalArgumentException("Only .csv files are supported.");
    }

    MerchantUser user = userRepo.findByGoogleSub(ownerSub)
        .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found."));
    String merchantId = user.getActiveMerchantId();

    List<Transaction> parsed;
    try (InputStream is = file.getInputStream()) {
      parsed = parseStream(merchantId, is);
    } catch (IOException ex) {
      throw new IllegalArgumentException("Could not read uploaded CSV file.", ex);
    }

    if (parsed.isEmpty()) {
      throw new IllegalArgumentException("CSV file contains no transaction rows.");
    }

    int inserted = gatewayService.saveDeduplicated(parsed);
    parsed.stream().limit(5).forEach(tx ->
        streamService.publishPayment(merchantId, TransactionResponse.from(tx)));

    String msg = String.format(
        "Imported %d rows from CSV into %s (%d new, %d duplicates skipped).",
        parsed.size(), merchantId, inserted, parsed.size() - inserted);

    return new SyncResultResponse(
        merchantId, "CSV_IMPORT", parsed.size(), inserted, parsed.size() - inserted, LocalDateTime.now(), msg);
  }

  List<Transaction> parseStream(String merchantId, InputStream inputStream) throws IOException {
    BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
    String headerLine = reader.readLine();
    if (headerLine == null || headerLine.isBlank()) {
      throw new IllegalArgumentException("CSV header row is missing.");
    }

    String[] headers = splitCsvLine(headerLine);
    Map<String, Integer> colIndex = new HashMap<>();
    for (int i = 0; i < headers.length; i++) {
      colIndex.put(headers[i].trim().toLowerCase(Locale.ROOT), i);
    }

    requireColumns(colIndex, "reference_id", "amount", "status");

    List<Transaction> rows = new ArrayList<>();
    String line;
    int lineNum = 1;
    while ((line = reader.readLine()) != null) {
      lineNum++;
      if (line.isBlank()) {
        continue;
      }
      if (rows.size() >= MAX_CSV_ROWS) {
        throw new IllegalArgumentException("CSV upload supports at most " + MAX_CSV_ROWS + " rows per file.");
      }

      String[] cells = splitCsvLine(line);
      String refId = readCell(cells, colIndex, "reference_id");
      String customer = readCellOrDefault(cells, colIndex, "customer_label", "CSV Customer");
      String rawMethod = readCellOrDefault(cells, colIndex, "payment_method", "UPI").toUpperCase(Locale.ROOT);
      String method = List.of("UPI", "CARD", "WALLET", "NETBANKING").contains(rawMethod) ? rawMethod : "UPI";
      String channel = readCellOrDefault(cells, colIndex, "payment_channel", method).toUpperCase(Locale.ROOT);

      BigDecimal amount = parseAmount(readCell(cells, colIndex, "amount"), lineNum);
      String status = readCell(cells, colIndex, "status").toUpperCase(Locale.ROOT);
      if (!List.of("SUCCESS", "FAILED", "PENDING").contains(status)) {
        throw new IllegalArgumentException("Invalid status '" + status + "' on CSV row " + lineNum);
      }

      String failureReason = readCellOrDefault(cells, colIndex, "failure_reason", null);
      if ("FAILED".equals(status) && (failureReason == null || failureReason.isBlank())) {
        failureReason = "GATEWAY_DECLINED";
      }

      String timeRaw = readCellOrDefault(cells, colIndex, "transaction_time", "");
      LocalDateTime txTime = parseTime(timeRaw, lineNum);

      BigDecimal fee = parseOptionalAmount(readCellOrDefault(cells, colIndex, "fee_amount", ""));
      String settlementStatus = readCellOrDefault(cells, colIndex, "settlement_status", "");
      BigDecimal settled = parseOptionalAmount(readCellOrDefault(cells, colIndex, "settled_amount", ""));

      if ("SUCCESS".equals(status)) {
        if (settlementStatus.isBlank()) {
          settlementStatus = txTime.toLocalDate().equals(LocalDate.now())
              ? "PENDING_SETTLEMENT"
              : "SETTLED";
        }
        if (settled == null && "SETTLED".equalsIgnoreCase(settlementStatus)) {
          settled = amount.subtract(fee != null ? fee : BigDecimal.ZERO).max(BigDecimal.ZERO);
        }
      } else {
        settlementStatus = "NOT_APPLICABLE";
        fee = BigDecimal.ZERO;
        settled = BigDecimal.ZERO;
      }

      String batchId = "SETTLED".equalsIgnoreCase(settlementStatus) || "DISCREPANCY".equalsIgnoreCase(settlementStatus)
          ? "CSV-" + txTime.toLocalDate().format(BATCH_DATE_FMT)
          : null;

      rows.add(new Transaction(
          merchantId,
          refId,
          customer,
          method,
          channel,
          amount.setScale(2, RoundingMode.HALF_UP),
          (fee != null ? fee : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP),
          (settled != null ? settled : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP),
          status,
          failureReason,
          settlementStatus.toUpperCase(Locale.ROOT),
          batchId,
          txTime,
          batchId != null ? txTime.plusDays(1) : null
      ));
    }

    return rows;
  }

  private void requireColumns(Map<String, Integer> colIndex, String... required) {
    for (String col : required) {
      if (!colIndex.containsKey(col)) {
        throw new IllegalArgumentException(
            "CSV missing required column '" + col + "'. Expected columns: reference_id,customer_label,payment_method,payment_channel,amount,status,failure_reason,settlement_status,transaction_time");
      }
    }
  }

  private String readCell(String[] cells, Map<String, Integer> colIndex, String col) {
    Integer idx = colIndex.get(col);
    if (idx == null || idx >= cells.length || cells[idx].trim().isBlank()) {
      throw new IllegalArgumentException("Missing value for '" + col + "' in CSV.");
    }
    return cells[idx].trim();
  }

  private String readCellOrDefault(
      String[] cells, Map<String, Integer> colIndex, String col, String fallback) {
    Integer idx = colIndex.get(col);
    if (idx == null || idx >= cells.length) {
      return fallback;
    }
    String val = cells[idx].trim();
    return val.isBlank() ? fallback : val;
  }

  private BigDecimal parseAmount(String raw, int lineNum) {
    try {
      BigDecimal val = new BigDecimal(raw.replace(",", ""));
      if (val.compareTo(BigDecimal.ZERO) <= 0) {
        throw new IllegalArgumentException("Amount must be positive on CSV row " + lineNum);
      }
      return val;
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException("Invalid numeric amount '" + raw + "' on CSV row " + lineNum);
    }
  }

  private BigDecimal parseOptionalAmount(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return new BigDecimal(raw.replace(",", ""));
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  private LocalDateTime parseTime(String raw, int lineNum) {
    if (raw == null || raw.isBlank()) {
      return LocalDateTime.now();
    }
    try {
      if (raw.length() == 10) {
        return LocalDate.parse(raw).atTime(12, 0);
      }
      return LocalDateTime.parse(raw.replace(" ", "T"));
    } catch (Exception ex) {
      throw new IllegalArgumentException(
          "Invalid transaction_time '" + raw + "' on CSV row " + lineNum + " (use YYYY-MM-DD or YYYY-MM-DDTHH:MM:SS)");
    }
  }

  private String[] splitCsvLine(String line) {
    return line.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
  }
}
