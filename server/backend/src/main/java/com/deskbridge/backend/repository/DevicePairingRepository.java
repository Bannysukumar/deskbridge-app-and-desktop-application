package com.deskbridge.backend.repository;

import java.util.Optional;
import com.deskbridge.backend.model.DevicePairing;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface DevicePairingRepository extends MongoRepository<DevicePairing, String> {
    Optional<DevicePairing> findByPairingCode(String pairingCode);
}
