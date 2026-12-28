package com.comercialhub.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(UUID companyId, UUID actorUserId, String action, String entityType,
                       UUID entityId, Map<String, Object> details) {
        Map<String, Object> safeDetails = details == null ? Map.of() : details;
        auditLogRepository.save(new AuditLog(companyId, actorUserId, action, entityType, entityId, safeDetails));
        log.info("AUDIT action={} companyId={} actorUserId={} entityType={} entityId={} details={}",
                action, companyId, actorUserId, entityType, entityId, safeDetails);
    }
}
