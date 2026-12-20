package com.deskbridge.backend.repository;

import java.util.List;
import com.deskbridge.backend.model.DeviceCommand;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeviceCommandRepository extends MongoRepository<DeviceCommand, String> {
    List<DeviceCommand> findByDeviceIdOrderByCreatedAtDesc(String deviceId);

    List<DeviceCommand> findByDeviceIdAndStatusOrderByCreatedAtAsc(String deviceId, String status);
}
