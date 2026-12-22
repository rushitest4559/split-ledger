package com.splitledger.split_ledger.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AuditService {

    private final AuditLogRepository repository;
    private final JsonMapper jsonMapper;
    private final HttpServletRequest request;

    public AuditService(AuditLogRepository repository, JsonMapper jsonMapper,
                        HttpServletRequest request) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.request = request;
    }

    // MANDATORY: must run inside the caller's transaction
    @Transactional(propagation = Propagation.MANDATORY)
    public void log(Long actorId, Long groupId, AuditAction action, String entityType,
                    Long entityId, Object oldValue, Object newValue) {
        repository.save(new AuditLog(actorId, groupId, action, entityType, entityId,
                toJson(oldValue), toJson(newValue), request.getRemoteAddr()));
    }

    private String toJson(Object value) {
        return value == null ? null : jsonMapper.writeValueAsString(value);
    }
}