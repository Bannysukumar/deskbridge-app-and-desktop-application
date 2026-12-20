package com.deskbridge.backend.repository;

import java.util.List;
import com.deskbridge.backend.model.FileTransfer;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FileTransferRepository extends MongoRepository<FileTransfer, String> {
    List<FileTransfer> findByRequesterUserIdOrderByCreatedAtDesc(String requesterUserId);
    List<FileTransfer> findByDeviceIdOrderByCreatedAtDesc(String deviceId);
}
