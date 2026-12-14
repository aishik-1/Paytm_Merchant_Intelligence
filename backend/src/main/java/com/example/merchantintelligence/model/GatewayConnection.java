package com.example.merchantintelligence.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * Stores a merchant's connected payment gateway profile (e.g., Razorpay or Paytm Sandbox).
 * API secrets are encrypted at rest and never returned in API responses.
 */
@Entity
@Table(
    name = "gateway_connections",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_owner_merchant", columnNames = {"owner_sub", "merchant_id"})
    }
)
public class GatewayConnection {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_sub", nullable = false, length = 128)
  private String ownerSub;

  @Column(nullable = false, length = 40)
  private String provider;

  @Column(name = "merchant_id", nullable = false, length = 64)
  private String merchantId;

  @Column(name = "display_name", nullable = false, length = 120)
  private String displayName;

  @Column(name = "masked_key_hint", length = 64)
  private String maskedKeyHint;

  @Column(name = "encrypted_secret", columnDefinition = "TEXT")
  private String encryptedSecret;

  @Column(nullable = false, length = 30)
  private String status;

  @Column(name = "last_synced_at")
  private LocalDateTime lastSyncedAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public GatewayConnection() {
  }

  public GatewayConnection(
      String ownerSub,
      String provider,
      String merchantId,
      String displayName,
      String maskedKeyHint,
      String encryptedSecret,
      String status,
      LocalDateTime createdAt) {
    this.ownerSub = ownerSub;
    this.provider = provider;
    this.merchantId = merchantId;
    this.displayName = displayName;
    this.maskedKeyHint = maskedKeyHint;
    this.encryptedSecret = encryptedSecret;
    this.status = status;
    this.createdAt = createdAt;
  }

  public Long getId() {
    return id;
  }

  public String getOwnerSub() {
    return ownerSub;
  }

  public String getProvider() {
    return provider;
  }

  public String getMerchantId() {
    return merchantId;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getMaskedKeyHint() {
    return maskedKeyHint;
  }

  public String getEncryptedSecret() {
    return encryptedSecret;
  }

  public String getStatus() {
    return status;
  }

  public LocalDateTime getLastSyncedAt() {
    return lastSyncedAt;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void updateCredentials(
      String provider,
      String displayName,
      String maskedKeyHint,
      String encryptedSecret) {
    this.provider = provider;
    this.displayName = displayName;
    this.maskedKeyHint = maskedKeyHint;
    this.encryptedSecret = encryptedSecret;
    this.status = "CONNECTED";
  }

  public void markSynced(LocalDateTime syncTime) {
    this.lastSyncedAt = syncTime;
    this.status = "CONNECTED";
  }
}
