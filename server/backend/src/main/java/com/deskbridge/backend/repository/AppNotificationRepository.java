package com.deskbridge.backend.repository;

import java.util.List;
import com.deskbridge.backend.model.AppNotification;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AppNotificationRepository extends MongoRepository<AppNotification, String> {
    List<AppNotification> findByUserIdOrderByCreatedAtDesc(String userId);
}
