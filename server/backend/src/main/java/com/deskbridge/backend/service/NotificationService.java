package com.deskbridge.backend.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.deskbridge.backend.model.AppNotification;
import com.deskbridge.backend.model.MobileDevice;
import com.deskbridge.backend.repository.AppNotificationRepository;
import com.deskbridge.backend.repository.MobileDeviceRepository;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final AppNotificationRepository notificationRepository;
    private final MobileDeviceRepository mobileDeviceRepository;
    private final RealtimeEventPublisher eventPublisher;
    private final FcmPushClient fcmPushClient;

    public NotificationService(
            AppNotificationRepository notificationRepository,
            MobileDeviceRepository mobileDeviceRepository,
            RealtimeEventPublisher eventPublisher,
            FcmPushClient fcmPushClient
    ) {
        this.notificationRepository = notificationRepository;
        this.mobileDeviceRepository = mobileDeviceRepository;
        this.eventPublisher = eventPublisher;
        this.fcmPushClient = fcmPushClient;
    }

    public AppNotification notifyUser(String userId, String title, String body, String category) {
        AppNotification notification = new AppNotification();
        notification.setUserId(userId);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setCategory(category);
        notification.setRead(false);
        notification = notificationRepository.save(notification);
        eventPublisher.publishToUser(userId, "notification", notification);

        List<MobileDevice> devices = mobileDeviceRepository.findByUserId(userId);
        for (MobileDevice device : devices) {
            String token = device.getPushToken();
            if (fcmPushClient.isEnabled()) {
                fcmPushClient.send(token, title, body);
            } else {
                log.info("Push queued user={} tokenPrefix={} title={} (FCM Admin not configured)",
                        userId,
                        token.substring(0, Math.min(8, token.length())),
                        title);
            }
        }
        return notification;
    }

    public MobileDevice registerPushToken(String userId, String token, String platform) {
        MobileDevice device = mobileDeviceRepository.findByPushToken(token).orElseGet(MobileDevice::new);
        device.setUserId(userId);
        device.setPushToken(token);
        device.setPlatform(platform == null ? "ANDROID" : platform);
        device.setUpdatedAt(Instant.now());
        return mobileDeviceRepository.save(device);
    }

    public List<AppNotification> list(String userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public void markRead(String userId, String notificationId) {
        notificationRepository.findById(notificationId).ifPresent(notification -> {
            if (userId.equals(notification.getUserId())) {
                notification.setRead(true);
                notificationRepository.save(notification);
            }
        });
    }
}
