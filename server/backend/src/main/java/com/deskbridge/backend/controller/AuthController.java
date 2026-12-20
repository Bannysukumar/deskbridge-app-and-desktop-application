package com.deskbridge.backend.controller;

import java.time.Duration;
import com.deskbridge.backend.dto.auth.AuthResponse;
import com.deskbridge.backend.dto.auth.LoginRequest;
import com.deskbridge.backend.dto.auth.RefreshRequest;
import com.deskbridge.backend.dto.auth.RegisterRequest;
import com.deskbridge.backend.security.AuthRateLimiter;
import com.deskbridge.backend.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiter authRateLimiter;

    public AuthController(AuthService authService, AuthRateLimiter authRateLimiter) {
        this.authService = authService;
        this.authRateLimiter = authRateLimiter;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest http
    ) {
        authRateLimiter.check("register", http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        authRateLimiter.check("login", http.getRemoteAddr(), 20, Duration.ofMinutes(1));
        return ResponseEntity.ok(authService.login(request, http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest http) {
        authRateLimiter.check("refresh", http.getRemoteAddr(), 60, Duration.ofMinutes(1));
        return ResponseEntity.ok(authService.refresh(request, http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request) {
        if (request != null) {
            authService.logout(request.getRefreshToken());
        }
        return ResponseEntity.noContent().build();
    }
}
