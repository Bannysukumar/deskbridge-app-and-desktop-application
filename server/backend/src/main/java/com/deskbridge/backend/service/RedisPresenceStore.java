package com.deskbridge.backend.service;

import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;

public class RedisPresenceStore implements PresenceStore {

    private static final Duration HEARTBEAT_TTL = Duration.ofSeconds(90);
    private final StringRedisTemplate redisTemplate;

    public RedisPresenceStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void markOnline(String deviceId) {
        redisTemplate.opsForValue().set(key(deviceId), "1", HEARTBEAT_TTL);
    }

    @Override
    public void markOffline(String deviceId) {
        redisTemplate.delete(key(deviceId));
    }

    @Override
    public boolean isOnline(String deviceId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key(deviceId)));
    }

    @Override
    public Optional<String> getPairingOwner(String pairingCode) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(pairingKey(pairingCode)));
    }

    @Override
    public void storePairingCode(String pairingCode, String ownerId, Duration ttl) {
        redisTemplate.opsForValue().set(pairingKey(pairingCode), ownerId, ttl);
    }

    @Override
    public void clearPairingCode(String pairingCode) {
        redisTemplate.delete(pairingKey(pairingCode));
    }

    private String key(String deviceId) {
        return "presence:device:" + deviceId;
    }

    private String pairingKey(String pairingCode) {
        return "pairing:" + pairingCode;
    }
}
