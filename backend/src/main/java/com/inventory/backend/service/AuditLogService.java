package com.inventory.backend.service;

import com.inventory.backend.filter.RequestIdFilter;
import com.inventory.backend.model.AuditLog;
import com.inventory.backend.repository.AuditLogRepository;
import com.inventory.backend.tenant.BranchContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final AuditLogRepository repo;

    @Transactional
    public void log(Long userId, String username, String action,
                    String entityType, String entityId, String details) {
        logChange(userId, username, action, entityType, entityId, null, details, "SUCCESS");
    }

    @Transactional
    public void logChange(Long userId, String username, String action,
                          String entityType, String entityId,
                          String previousValue, String newValue, String outcome) {
        String branchId = BranchContext.getCurrentBranchId();
        String correlationId = MDC.get(RequestIdFilter.MDC_REQUEST_ID_KEY);
        String ipAddress = resolveClientIp();

        repo.save(AuditLog.builder()
                .userId(userId)
                .username(username)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .previousValue(previousValue)
                .newValue(newValue)
                .branchId(branchId)
                .correlationId(correlationId)
                .ipAddress(ipAddress)
                .outcome(outcome != null ? outcome : "SUCCESS")
                .build());
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> search(String action, String entityType, Long userId,
                                 LocalDateTime from, LocalDateTime to, Pageable pageable) {
        String branchId = BranchContext.getCurrentBranchId();
        return repo.search(
                blankToNull(branchId),
                blankToNull(action),
                blankToNull(entityType),
                userId,
                from,
                to,
                pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getRecent() { return repo.findTop100ByOrderByTimestampDesc(); }

    @Transactional(readOnly = true)
    public List<AuditLog> getByUser(Long userId) { return repo.findByUserIdOrderByTimestampDesc(userId); }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String resolveClientIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return null;
        }
        HttpServletRequest req = servletAttrs.getRequest();
        String forwarded = req.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
