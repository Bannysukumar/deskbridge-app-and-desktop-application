package com.deskbridge.backend.repository;

import java.util.List;
import com.deskbridge.backend.model.CameraSession;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CameraSessionRepository extends MongoRepository<CameraSession, String> {
    List<CameraSession> findByDeviceIdAndStatusOrderByCreatedAtDesc(String deviceId, String status);
    List<CameraSession> findByRequesterUserIdOrderByCreatedAtDesc(String requesterUserId);
}
