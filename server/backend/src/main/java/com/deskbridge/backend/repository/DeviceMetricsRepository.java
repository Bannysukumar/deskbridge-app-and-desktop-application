package com.deskbridge.backend.repository;

import java.util.Optional;
import com.deskbridge.backend.model.DeviceMetrics;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeviceMetricsRepository extends MongoRepository<DeviceMetrics, String> {
    Optional<DeviceMetrics> findFirstByDeviceIdOrderByCreatedAtDesc(String deviceId);
}
