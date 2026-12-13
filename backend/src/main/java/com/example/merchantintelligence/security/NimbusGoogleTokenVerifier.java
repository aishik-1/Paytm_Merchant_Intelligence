package com.example.merchantintelligence.security;

import java.util.List;
import java.util.Set;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Verifies Google ID tokens against Google's official JWKS endpoint using RS256 signatures.
 */
@Component
public class NimbusGoogleTokenVerifier implements GoogleTokenVerifier {

  private static final String GOOGLE_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";
  private static final Set<String> VALID_ISSUERS = Set.of(
      "https://accounts.google.com",
      "accounts.google.com"
  );

  private volatile JwtDecoder jwtDecoder;

  @Override
  public GoogleUserClaims verifyIdToken(String idToken, String expectedClientId) {
    if (expectedClientId == null || expectedClientId.isBlank()) {
      throw new IllegalStateException("Google OAuth Client ID is not configured on the server.");
    }
    if (idToken == null || idToken.isBlank()) {
      throw new BadCredentialsException("Missing Google ID token.");
    }

    try {
      Jwt jwt = getDecoder().decode(idToken.trim());

      String issuer = jwt.getIssuer() != null ? jwt.getIssuer().toString() : "";
      if (!VALID_ISSUERS.contains(issuer)) {
        throw new BadCredentialsException("Invalid Google token issuer.");
      }

      List<String> audiences = jwt.getAudience();
      if (audiences == null || !audiences.contains(expectedClientId)) {
        throw new BadCredentialsException("Google token audience does not match this application.");
      }

      Boolean emailVerified = jwt.getClaimAsBoolean("email_verified");
      if (!Boolean.TRUE.equals(emailVerified)) {
        throw new BadCredentialsException("Google account email must be verified.");
      }

      String sub = jwt.getSubject();
      String email = jwt.getClaimAsString("email");
      if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
        throw new BadCredentialsException("Google token is missing required user claims.");
      }

      String name = jwt.getClaimAsString("name");
      if (name == null || name.isBlank()) {
        name = email;
      }
      String picture = jwt.getClaimAsString("picture");

      return new GoogleUserClaims(sub, email, name, picture);
    } catch (JwtException ex) {
      throw new BadCredentialsException("Invalid or expired Google ID token.", ex);
    }
  }

  private JwtDecoder getDecoder() {
    JwtDecoder current = this.jwtDecoder;
    if (current == null) {
      synchronized (this) {
        current = this.jwtDecoder;
        if (current == null) {
          current = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWKS_URI).build();
          this.jwtDecoder = current;
        }
      }
    }
    return current;
  }
}
