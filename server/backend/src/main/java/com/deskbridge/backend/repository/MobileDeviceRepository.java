package com.deskbridge.backend.repository;

import java.util.List;
import java.util.Optional;
import com.deskbridge.backend.model.MobileDevice;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface MobileDeviceRepository extends MongoRepository<MobileDevice, String> {
    Optional<MobileDevice> findByPushToken(String pushToken);
    List<MobileDevice> findByUserId(String userId);
}
