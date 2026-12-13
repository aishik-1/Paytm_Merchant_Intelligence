package com.example.merchantintelligence.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Paginated transaction search result along with filtered summary value.
 */
public record PagedTransactionResponse(
    List<TransactionResponse> items,
    long totalElements,
    int totalPages,
    int page,
    int size,
    BigDecimal filteredSuccessAmount
) {
}
