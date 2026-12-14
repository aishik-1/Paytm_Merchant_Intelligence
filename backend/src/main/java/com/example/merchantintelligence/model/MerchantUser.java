package com.example.merchantintelligence.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Authenticated merchant user synced from Google Sign-In (or local demo preview).
 */
@Entity
@Table(name = "merchant_users")
public class MerchantUser {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "google_sub", nullable = false, unique = true, length = 128)
  private String googleSub;

  @Column(nullable = false, unique = true, length = 180)
  private String email;

  @Column(name = "full_name", nullable = false, length = 150)
  private String fullName;

  @Column(name = "picture_url", length = 500)
  private String pictureUrl;

  @Column(name = "merchant_name", nullable = false, length = 150)
  private String merchantName;

  @Column(name = "active_merchant_id", length = 64)
  private String activeMerchantId;

  @Column(name = "auth_provider", nullable = false, length = 30)
  private String authProvider;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "last_login_at", nullable = false)
  private LocalDateTime lastLoginAt;

  public MerchantUser() {
  }

  public MerchantUser(
      String googleSub,
      String email,
      String fullName,
      String pictureUrl,
      String merchantName,
      String authProvider,
      LocalDateTime createdAt,
      LocalDateTime lastLoginAt) {
    this.googleSub = googleSub;
    this.email = email;
    this.fullName = fullName;
    this.pictureUrl = pictureUrl;
    this.merchantName = merchantName;
    this.authProvider = authProvider;
    this.createdAt = createdAt;
    this.lastLoginAt = lastLoginAt;
  }

  public Long getId() {
    return id;
  }

  public String getGoogleSub() {
    return googleSub;
  }

  public String getEmail() {
    return email;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPictureUrl() {
    return pictureUrl;
  }

  public String getMerchantName() {
    return merchantName;
  }

  public String getActiveMerchantId() {
    return (activeMerchantId == null || activeMerchantId.isBlank())
        ? Transaction.DEFAULT_DEMO_MERCHANT_ID
        : activeMerchantId;
  }

  public void switchActiveMerchant(String merchantId, String merchantName) {
    this.activeMerchantId = (merchantId == null || merchantId.isBlank())
        ? Transaction.DEFAULT_DEMO_MERCHANT_ID
        : merchantId.trim();
    if (merchantName != null && !merchantName.isBlank()) {
      this.merchantName = merchantName.trim();
    }
  }

  public String getAuthProvider() {
    return authProvider;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getLastLoginAt() {
    return lastLoginAt;
  }

  public void recordLogin(String fullName, String pictureUrl, LocalDateTime loginTime) {
    if (fullName != null && !fullName.isBlank()) {
      this.fullName = fullName;
    }
    if (pictureUrl != null && !pictureUrl.isBlank()) {
      this.pictureUrl = pictureUrl;
    }
    this.lastLoginAt = loginTime;
  }
}
