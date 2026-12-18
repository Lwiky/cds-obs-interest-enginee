package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.persistence.AuditRepository;
import com.hsbc.obs.interest.persistence.entity.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** FR-11: every operator action is recorded with entity and detail. */
@Service
public class AuditService {

    private final AuditRepository audits;

    public AuditService(AuditRepository audits) {
        this.audits = audits;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String operator, String action, String entityType, String entityId, String detail) {
        audits.save(AuditEntity.of(operator == null || operator.isBlank() ? "ops.user" : operator,
                action, entityType, entityId, detail));
    }

    @Transactional(readOnly = true)
    public List<AuditEntity> recent(int limit) {
        return audits.findTop100ByOrderByOccurredAtDesc().stream().limit(Math.min(limit, 100)).toList();
    }
}
