package com.deskbridge.backend;

import com.deskbridge.backend.model.User;
import com.deskbridge.backend.repository.UserRepository;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Live Mongo + Redis smoke test. Skips automatically when Docker is unavailable.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class MongoRedisIntegrationTest {

    @BeforeAll
    static void requireDocker() {
        Assumptions.assumeTrue(
                DockerClientFactory.instance().isDockerAvailable(),
                "Docker not available — skipping live Mongo/Redis integration test"
        );
    }

    @Container
    static final MongoDBContainer mongo = new MongoDBContainer(DockerImageName.parse("mongo:7"));

    @Container
    @SuppressWarnings("resource")
    static final GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379).toString());
        registry.add(
                "deskbridge.jwt.access-secret",
                () -> "dev-only-change-me-access-secret-must-be-at-least-64-characters-long"
        );
        registry.add(
                "deskbridge.jwt.refresh-secret",
                () -> "dev-only-change-me-refresh-secret-must-be-at-least-64-characters-long"
        );
        registry.add("deskbridge.admin.bootstrap-email", () -> "");
        registry.add("deskbridge.admin.bootstrap-password", () -> "");
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void mongoRoundTrip() {
        User user = new User();
        user.setEmail("integration@deskbridge.local");
        user.setPasswordHash("unused");
        user.setDisplayName("Integration");
        User saved = userRepository.save(user);
        assertThat(userRepository.findById(saved.getId())).isPresent();
        userRepository.deleteById(saved.getId());
    }

    @Test
    void redisRoundTrip() {
        redisTemplate.opsForValue().set("deskbridge:integration", "ok");
        assertThat(redisTemplate.opsForValue().get("deskbridge:integration")).isEqualTo("ok");
        redisTemplate.delete("deskbridge:integration");
    }
}
