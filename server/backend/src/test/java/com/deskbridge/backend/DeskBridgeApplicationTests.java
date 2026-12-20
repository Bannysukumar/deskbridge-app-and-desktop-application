package com.deskbridge.backend;

import com.deskbridge.backend.repository.AppNotificationRepository;
import com.deskbridge.backend.repository.AuditLogRepository;
import com.deskbridge.backend.repository.CameraSessionRepository;
import com.deskbridge.backend.repository.DeviceCommandRepository;
import com.deskbridge.backend.repository.DeviceMetricsRepository;
import com.deskbridge.backend.repository.DevicePairingRepository;
import com.deskbridge.backend.repository.DeviceRepository;
import com.deskbridge.backend.repository.FileTransferRepository;
import com.deskbridge.backend.repository.MobileDeviceRepository;
import com.deskbridge.backend.repository.RefreshTokenRepository;
import com.deskbridge.backend.repository.RemoteSessionRepository;
import com.deskbridge.backend.repository.UserRepository;
import com.deskbridge.backend.service.InMemoryPresenceStore;
import com.deskbridge.backend.service.PresenceStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration",
        "deskbridge.jwt.access-secret=dev-only-change-me-access-secret-must-be-at-least-64-characters-long",
        "deskbridge.jwt.refresh-secret=dev-only-change-me-refresh-secret-must-be-at-least-64-characters-long",
        "deskbridge.admin.bootstrap-email=",
        "deskbridge.admin.bootstrap-password="
})
class DeskBridgeApplicationTests {

    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private DeviceRepository deviceRepository;
    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;
    @MockitoBean
    private DevicePairingRepository devicePairingRepository;
    @MockitoBean
    private RemoteSessionRepository remoteSessionRepository;
    @MockitoBean
    private DeviceCommandRepository deviceCommandRepository;
    @MockitoBean
    private AuditLogRepository auditLogRepository;
    @MockitoBean
    private DeviceMetricsRepository deviceMetricsRepository;
    @MockitoBean
    private FileTransferRepository fileTransferRepository;
    @MockitoBean
    private CameraSessionRepository cameraSessionRepository;
    @MockitoBean
    private AppNotificationRepository appNotificationRepository;
    @MockitoBean
    private MobileDeviceRepository mobileDeviceRepository;

    @Test
    void contextLoads() {
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        @Primary
        PresenceStore presenceStore() {
            return new InMemoryPresenceStore();
        }
    }
}
