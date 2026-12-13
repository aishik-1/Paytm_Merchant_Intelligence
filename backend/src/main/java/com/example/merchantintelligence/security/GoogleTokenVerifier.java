package com.example.merchantintelligence.security;

/**
 * Verifies Google Identity Services ID tokens and extracts validated user claims.
 */
public interface GoogleTokenVerifier {

  GoogleUserClaims verifyIdToken(String idToken, String expectedClientId);

  record GoogleUserClaims(
      String subject,
      String email,
      String fullName,
      String pictureUrl
  ) {
  }
}
