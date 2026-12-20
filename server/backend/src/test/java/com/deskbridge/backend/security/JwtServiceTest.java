package com.deskbridge.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import com.deskbridge.backend.config.DeskBridgeProperties;
import com.deskbridge.backend.model.UserRole;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        DeskBridgeProperties properties = new DeskBridgeProperties();
        properties.getJwt().setAccessSecret("dev-only-change-me-access-secret-must-be-at-least-64-characters-long");
        properties.getJwt().setRefreshSecret("dev-only-change-me-refresh-secret-must-be-at-least-64-characters-long");
        properties.getJwt().setAccessTtlMinutes(15);
        properties.getJwt().setRefreshTtlDays(30);
        jwtService = new JwtService(properties);
    }

    @Test
    void createsAndParsesAccessToken() {
        String token = jwtService.createAccessToken("user-1", "a@b.com", List.of(UserRole.USER));
        Claims claims = jwtService.parseAccessToken(token);
        assertEquals("user-1", claims.getSubject());
        assertEquals("a@b.com", claims.get("email"));
        assertEquals("access", claims.get("typ"));
        assertTrue(jwtService.accessTtlSeconds() > 0);
    }
}
