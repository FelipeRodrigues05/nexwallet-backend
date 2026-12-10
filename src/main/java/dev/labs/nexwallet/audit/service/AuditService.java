package dev.labs.nexwallet.audit.service;

import dev.labs.nexwallet.audit.enums.AuditAction;
import dev.labs.nexwallet.audit.model.AuditLog;
import dev.labs.nexwallet.audit.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public void log(Long userId, AuditAction action, String description, String ipAddress) {
        AuditLog entry = new AuditLog();
        entry.setUserId(userId);
        entry.setAction(action);
        entry.setDescription(description);
        entry.setIpAddress(ipAddress);
        auditLogRepository.save(entry);
    }

    public void log(Long userId, AuditAction action, String description) {
        log(userId, action, description, "system");
    }

    public Page<AuditLog> listByUser(Long userId, Pageable pageable) {
        return auditLogRepository.findByUserId(userId, pageable);
    }
}
