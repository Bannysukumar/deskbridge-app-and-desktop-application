package com.deskbridge.backend.security;

import java.time.Duration;
import com.deskbridge.backend.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthRateLimiterTest {

    @Test
    void allowsWithinLimitThenBlocks() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        assertDoesNotThrow(() -> limiter.check("login", "127.0.0.1", 2, Duration.ofMinutes(1)));
        assertDoesNotThrow(() -> limiter.check("login", "127.0.0.1", 2, Duration.ofMinutes(1)));
        ApiException ex = assertThrows(
                ApiException.class,
                () -> limiter.check("login", "127.0.0.1", 2, Duration.ofMinutes(1))
        );
        assertEquals("RATE_LIMITED", ex.getCode());
    }

    @Test
    void isolatesClients() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        assertDoesNotThrow(() -> limiter.check("login", "10.0.0.1", 1, Duration.ofMinutes(1)));
        assertDoesNotThrow(() -> limiter.check("login", "10.0.0.2", 1, Duration.ofMinutes(1)));
    }
}
