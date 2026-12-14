package com.example.merchantintelligence.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.merchantintelligence.dto.AuthConfigResponse;
import com.example.merchantintelligence.dto.AuthResponse;
import com.example.merchantintelligence.model.MerchantUser;
import com.example.merchantintelligence.repository.MerchantUserRepository;
import com.example.merchantintelligence.security.GoogleTokenVerifier;
import com.example.merchantintelligence.security.GoogleTokenVerifier.GoogleUserClaims;
import com.example.merchantintelligence.security.JwtSessionService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  @Mock
  private MerchantUserRepository userRepository;

  @Mock
  private GoogleTokenVerifier googleTokenVerifier;

  private JwtSessionService jwtSessionService;

  @BeforeEach
  void setUp() {
    jwtSessionService = new JwtSessionService("test-secret-for-unit-tests-only-32bytes", 60);
  }

  @Test
  void loginWithGoogleVerifiesIdTokenAndIssuesSignedSessionJwt() {
    AuthService authService = new AuthService(
        "test-client-id.apps.googleusercontent.com",
        "",
        userRepository,
        googleTokenVerifier,
        jwtSessionService
    );

    when(googleTokenVerifier.verifyIdToken("valid-google-jwt", "test-client-id.apps.googleusercontent.com"))
        .thenReturn(new GoogleUserClaims(
            "google-sub-123",
            "merchant@example.com",
            "Ziyad Merchant",
            "https://example.com/avatar.png"
        ));
    when(userRepository.findByGoogleSub("google-sub-123")).thenReturn(Optional.empty());
    when(userRepository.findByEmailIgnoreCase("merchant@example.com")).thenReturn(Optional.empty());
    when(userRepository.save(any(MerchantUser.class))).thenAnswer(inv -> inv.getArgument(0));

    AuthResponse response = authService.loginWithGoogle("valid-google-jwt");

    assertThat(response.user().email()).isEqualTo("merchant@example.com");
    assertThat(response.user().authProvider()).isEqualTo("GOOGLE");
    assertThat(response.user().activeMerchantId()).startsWith("USER_");
    assertThat(jwtSessionService.verifyToken(response.token())).isPresent();

    AuthConfigResponse config = authService.getConfig();
    assertThat(config.googleEnabled()).isTrue();
    assertThat(config.demoLoginEnabled()).isFalse();
  }

  @Test
  void demoLoginIsDisabledAutomaticallyWhenGoogleClientIdIsConfigured() {
    AuthService strictAuthService = new AuthService(
        "test-client-id.apps.googleusercontent.com",
        "",
        userRepository,
        googleTokenVerifier,
        jwtSessionService
    );

    assertThatThrownBy(strictAuthService::loginAsDemoMerchant)
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void rejectsInvalidGoogleTokens() {
    AuthService authService = new AuthService(
        "test-client-id.apps.googleusercontent.com",
        "false",
        userRepository,
        googleTokenVerifier,
        jwtSessionService
    );

    when(googleTokenVerifier.verifyIdToken("bad-token", "test-client-id.apps.googleusercontent.com"))
        .thenThrow(new BadCredentialsException("Invalid token"));

    assertThatThrownBy(() -> authService.loginWithGoogle("bad-token"))
        .isInstanceOf(BadCredentialsException.class);
  }
}
