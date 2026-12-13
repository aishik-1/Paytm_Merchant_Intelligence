package com.example.merchantintelligence.security;

import com.example.merchantintelligence.model.MerchantUser;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies signed HS256 session JWTs for authenticated merchant users.
 */
@Service
public class JwtSessionService {

  private final byte[] secretKeyBytes;
  private final long expirationMinutes;

  public JwtSessionService(
      @Value("${app.auth.jwt-secret}") String secret,
      @Value("${app.auth.jwt-expiration-minutes:720}") long expirationMinutes) {
    this.secretKeyBytes = derive256BitKey(secret);
    this.expirationMinutes = Math.max(expirationMinutes, 15);
  }

  public String issueToken(MerchantUser user) {
    try {
      Instant now = Instant.now();
      Instant expiresAt = now.plusSeconds(expirationMinutes * 60);

      JWTClaimsSet claims = new JWTClaimsSet.Builder()
          .subject(user.getGoogleSub())
          .issuer("paytm-merchant-intelligence")
          .issueTime(Date.from(now))
          .expirationTime(Date.from(expiresAt))
          .claim("email", user.getEmail())
          .claim("name", user.getFullName())
          .claim("merchant", user.getMerchantName())
          .claim("provider", user.getAuthProvider())
          .build();

      SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
      JWSSigner signer = new MACSigner(secretKeyBytes);
      signedJwt.sign(signer);
      return signedJwt.serialize();
    } catch (JOSEException ex) {
      throw new IllegalStateException("Failed to sign session token.", ex);
    }
  }

  public Optional<AuthenticatedMerchant> verifyToken(String token) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      SignedJWT signedJwt = SignedJWT.parse(token.trim());
      JWSVerifier verifier = new MACVerifier(secretKeyBytes);
      if (!signedJwt.verify(verifier)) {
        return Optional.empty();
      }

      JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
      Date exp = claims.getExpirationTime();
      if (exp == null || exp.toInstant().isBefore(Instant.now())) {
        return Optional.empty();
      }

      String sub = claims.getSubject();
      String email = claims.getStringClaim("email");
      if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
        return Optional.empty();
      }

      return Optional.of(new AuthenticatedMerchant(
          sub,
          email,
          claims.getStringClaim("name"),
          claims.getStringClaim("merchant"),
          claims.getStringClaim("provider")
      ));
    } catch (ParseException | JOSEException ex) {
      return Optional.empty();
    }
  }

  private byte[] derive256BitKey(String rawSecret) {
    try {
      String safeSecret = rawSecret == null || rawSecret.isBlank()
          ? "fallback-dev-only-secret"
          : rawSecret;
      return MessageDigest.getInstance("SHA-256")
          .digest(safeSecret.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable.", ex);
    }
  }

  public record AuthenticatedMerchant(
      String subject,
      String email,
      String fullName,
      String merchantName,
      String authProvider
  ) {
  }
}
