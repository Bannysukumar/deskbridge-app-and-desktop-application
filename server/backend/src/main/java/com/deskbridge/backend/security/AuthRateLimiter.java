package com.deskbridge.backend.security;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.deskbridge.backend.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Simple sliding-window rate limiter for auth endpoints (per client IP + action).
 */
@Component
public class AuthRateLimiter {

    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public void check(String action, String clientIp, int maxRequests, Duration window) {
        String key = action + ":" + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp);
        long now = System.currentTimeMillis();
        long cutoff = now - window.toMillis();
        Deque<Long> hits = windows.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (hits) {
            while (!hits.isEmpty() && hits.peekFirst() < cutoff) {
                hits.removeFirst();
            }
            if (hits.size() >= maxRequests) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "RATE_LIMITED",
                        "Too many " + action + " attempts. Try again shortly."
                );
            }
            hits.addLast(now);
        }
    }
}
