package com.linlituan.saas.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.security.TenantContext;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditLogRepository logs;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository logs, ObjectMapper objectMapper) {
        this.logs = logs;
        this.objectMapper = objectMapper;
    }

    public void record(String action, String resource, String resourceId, Object detail) {
        TenantContext.Context context = TenantContext.require();
        record(context.tenantId(), context.userId(), context.username(),
                "MEMBER".equals(context.role()) ? "MEMBER" : "ADMIN", action, resource, resourceId, detail);
    }

    public void recordAsSystem(Long tenantId, String action, String resource, String resourceId, Object detail) {
        record(tenantId, null, "system", "SYSTEM", action, resource, resourceId, detail);
    }

    private void record(Long tenantId, Long actorId, String actorName, String actorType,
                        String action, String resource, String resourceId, Object detail) {
        AuditLog log = new AuditLog();
        log.setTenantId(tenantId);
        log.setActorType(actorType);
        log.setActorId(actorId);
        log.setActorName(actorName);
        log.setAction(action);
        log.setResource(resource);
        log.setResourceId(resourceId);
        try {
            log.setDetail(detail == null ? "" : objectMapper.writeValueAsString(detail));
        } catch (Exception ex) {
            log.setDetail(String.valueOf(detail));
        }
        logs.save(log);
    }
}

