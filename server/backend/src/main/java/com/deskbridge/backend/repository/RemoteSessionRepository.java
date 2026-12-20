package com.deskbridge.backend.repository;

import java.util.List;
import java.util.Optional;
import com.deskbridge.backend.model.RemoteSession;
import com.deskbridge.backend.model.SessionStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RemoteSessionRepository extends MongoRepository<RemoteSession, String> {
    List<RemoteSession> findByRequesterUserIdOrderByCreatedAtDesc(String requesterUserId);
    List<RemoteSession> findByOwnerIdOrderByCreatedAtDesc(String ownerId);
    Optional<RemoteSession> findByIdAndRequesterUserId(String id, String requesterUserId);
    Optional<RemoteSession> findByIdAndOwnerId(String id, String ownerId);
    long countByStatusIn(List<SessionStatus> statuses);
}
