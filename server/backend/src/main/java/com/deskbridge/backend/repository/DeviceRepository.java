package com.deskbridge.backend.repository;

import java.util.List;
import java.util.Optional;
import com.deskbridge.backend.model.Device;
import com.deskbridge.backend.model.DeviceStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DeviceRepository extends MongoRepository<Device, String> {
    List<Device> findByOwnerIdAndStatusNotOrderByUpdatedAtDesc(String ownerId, DeviceStatus status);
    List<Device> findByOwnerIdOrderByUpdatedAtDesc(String ownerId);
    Optional<Device> findByIdAndOwnerId(String id, String ownerId);
    Optional<Device> findByDeviceKey(String deviceKey);
    long countByStatus(DeviceStatus status);
}
