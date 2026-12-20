package com.deskbridge.backend.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.deskbridge.backend.config.DeskBridgeProperties;
import com.deskbridge.backend.dto.auth.AuthResponse;
import com.deskbridge.backend.dto.auth.LoginRequest;
import com.deskbridge.backend.dto.auth.RefreshRequest;
import com.deskbridge.backend.dto.auth.RegisterRequest;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.RefreshToken;
import com.deskbridge.backend.model.User;
import com.deskbridge.backend.model.UserRole;
import com.deskbridge.backend.repository.RefreshTokenRepository;
import com.deskbridge.backend.repository.UserRepository;
import com.deskbridge.backend.security.JwtService;
import com.deskbridge.backend.security.TokenHashUtil;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DeskBridgeProperties properties;
    private final AuditService auditService;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            DeskBridgeProperties properties,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.auditService = auditService;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email is already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setDisplayName(request.getDisplayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRoles(Set.of(UserRole.USER));
        user = userRepository.save(user);
        auditService.record(user.getId(), "USER_REGISTERED", "user", user.getId(), Map.of("email", email));
        return issueTokens(user, null, null);
    }

    public AuthResponse login(LoginRequest request, String ip, String userAgent) {
        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password"));
        if (!user.isEnabled() || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
        }
        auditService.record(user.getId(), "USER_LOGIN", "user", user.getId(), Map.of("ip", ip == null ? "" : ip));
        return issueTokens(user, ip, userAgent);
    }

    public AuthResponse refresh(RefreshRequest request, String ip, String userAgent) {
        Claims claims;
        try {
            claims = jwtService.parseRefreshToken(request.getRefreshToken());
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH", "Refresh token is invalid");
        }
        if (!"refresh".equals(claims.get("typ"))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH", "Refresh token is invalid");
        }
        String hash = TokenHashUtil.sha256(request.getRefreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH", "Refresh token is invalid"));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_REVOKED", "Refresh token is revoked or expired");
        }
        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User not found"));
        stored.setRevoked(true);
        AuthResponse response = issueTokens(user, ip, userAgent);
        stored.setReplacedByHash(TokenHashUtil.sha256(response.getRefreshToken()));
        refreshTokenRepository.save(stored);
        return response;
    }

    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(TokenHashUtil.sha256(refreshToken)).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            auditService.record(token.getUserId(), "USER_LOGOUT", "user", token.getUserId(), Map.of());
        });
    }

    private AuthResponse issueTokens(User user, String ip, String userAgent) {
        List<UserRole> roles = user.getRoles().stream().toList();
        String access = jwtService.createAccessToken(user.getId(), user.getEmail(), roles);
        String refresh = jwtService.createRefreshToken(user.getId());

        RefreshToken entity = new RefreshToken();
        entity.setUserId(user.getId());
        entity.setTokenHash(TokenHashUtil.sha256(refresh));
        entity.setExpiresAt(Instant.now().plusSeconds(properties.getJwt().getRefreshTtlDays() * 24 * 60 * 60));
        entity.setIpAddress(ip);
        entity.setUserAgent(userAgent);
        refreshTokenRepository.save(entity);

        AuthResponse response = new AuthResponse();
        response.setAccessToken(access);
        response.setRefreshToken(refresh);
        response.setExpiresIn(jwtService.accessTtlSeconds());
        response.setUserId(user.getId());
        response.setEmail(user.getEmail());
        response.setDisplayName(user.getDisplayName());
        response.setRoles(user.getRoles());
        return response;
    }
}
