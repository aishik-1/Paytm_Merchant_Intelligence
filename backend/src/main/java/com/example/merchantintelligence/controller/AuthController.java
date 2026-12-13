package com.example.merchantintelligence.controller;

import com.example.merchantintelligence.dto.AuthConfigResponse;
import com.example.merchantintelligence.dto.AuthResponse;
import com.example.merchantintelligence.dto.GoogleLoginRequest;
import com.example.merchantintelligence.dto.UserProfileResponse;
import com.example.merchantintelligence.security.JwtSessionService.AuthenticatedMerchant;
import com.example.merchantintelligence.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints for Google Sign-In, local demo preview, and current session profile.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @GetMapping("/config")
  public AuthConfigResponse config() {
    return authService.getConfig();
  }

  @PostMapping("/google")
  public AuthResponse googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
    return authService.loginWithGoogle(request.idToken());
  }

  @PostMapping("/demo")
  public AuthResponse demoLogin() {
    return authService.loginAsDemoMerchant();
  }

  @GetMapping("/me")
  public UserProfileResponse me(@AuthenticationPrincipal AuthenticatedMerchant principal) {
    return authService.getProfile(principal.subject());
  }
}
