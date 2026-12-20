package com.deskbridge.backend.config;

import com.deskbridge.backend.service.InMemoryPresenceStore;
import com.deskbridge.backend.service.PresenceStore;
import com.deskbridge.backend.service.RedisPresenceStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class PresenceConfig {

    @Bean
    @Primary
    @ConditionalOnBean(StringRedisTemplate.class)
    PresenceStore redisPresenceStore(StringRedisTemplate redisTemplate) {
        return new RedisPresenceStore(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(PresenceStore.class)
    PresenceStore inMemoryPresenceStore() {
        return new InMemoryPresenceStore();
    }
}
