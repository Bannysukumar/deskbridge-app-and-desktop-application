package com.deskbridge.backend.controller;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.User;
import com.deskbridge.backend.repository.UserRepository;
import com.deskbridge.backend.security.AuthRateLimiter;
import com.deskbridge.backend.security.TokenHashUtil;
import com.deskbridge.backend.service.MailService;
import com.deskbridge.backend.service.PresenceStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class PasswordResetController {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetController.class);

    private final UserRepository userRepository;
    private final PresenceStore presenceStore;
    private final PasswordEncoder passwordEncoder;
    private final AuthRateLimiter authRateLimiter;
    private final MailService mailService;

    public PasswordResetController(
            UserRepository userRepository,
            PresenceStore presenceStore,
            PasswordEncoder passwordEncoder,
            AuthRateLimiter authRateLimiter,
            MailService mailService
    ) {
        this.userRepository = userRepository;
        this.presenceStore = presenceStore;
        this.passwordEncoder = passwordEncoder;
        this.authRateLimiter = authRateLimiter;
        this.mailService = mailService;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgot(
            @RequestBody ForgotRequest request,
            HttpServletRequest http
    ) {
        authRateLimiter.check("forgot-password", http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        String email = request.email().trim().toLowerCase();
        // Always return generic response to avoid account enumeration.
        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            String raw = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID();
            String hash = TokenHashUtil.sha256(raw);
            presenceStore.storePairingCode("reset:" + hash, user.getId(), Duration.ofMinutes(30));
            mailService.sendPasswordReset(email, raw);
            log.info(
                    "Password reset token issued for userId={} smtpEnabled={}",
                    user.getId(),
                    mailService.isEnabled()
            );
        });
        return ResponseEntity.ok(Map.of("message", "If the account exists, reset instructions were sent"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> reset(
            @RequestBody ResetRequest request,
            HttpServletRequest http
    ) {
        authRateLimiter.check("reset-password", http.getRemoteAddr(), 10, Duration.ofMinutes(15));
        String hash = TokenHashUtil.sha256(request.token().trim());
        String userId = presenceStore.getPairingOwner("reset:" + hash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "RESET_INVALID", "Reset token invalid or expired"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "RESET_INVALID", "Reset token invalid or expired"));
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        presenceStore.clearPairingCode("reset:" + hash);
        return ResponseEntity.ok(Map.of("message", "Password updated"));
    }

    public record ForgotRequest(@Email @NotBlank String email) {
    }

    public record ResetRequest(@NotBlank String token, @NotBlank @Size(min = 8, max = 128) String newPassword) {
    }
}
