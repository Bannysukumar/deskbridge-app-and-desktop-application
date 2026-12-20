package com.deskbridge.backend.service;

import java.util.Map;
import com.deskbridge.backend.model.AuditLog;
import com.deskbridge.backend.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(String actorUserId, String action, String resourceType, String resourceId, Map<String, Object> metadata) {
        AuditLog log = new AuditLog();
        log.setActorUserId(actorUserId);
        log.setAction(action);
        log.setResourceType(resourceType);
        log.setResourceId(resourceId);
        log.setMetadata(metadata);
        auditLogRepository.save(log);
    }
}
