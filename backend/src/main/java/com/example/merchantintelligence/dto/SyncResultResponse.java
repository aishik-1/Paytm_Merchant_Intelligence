package com.example.merchantintelligence.dto;

import java.time.LocalDateTime;

/**
 * Summary returned after syncing a payment gateway or importing CSV records.
 */
public record SyncResultResponse(
    String merchantId,
    String provider,
    int fetchedCount,
    int insertedCount,
    int skippedDuplicates,
    LocalDateTime syncedAt,
    String message
) {
}
