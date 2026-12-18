package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** FR-11 audit trail. */
@Entity
@Table(name = "AUDIT_EVENT")
public class AuditEntity {

    @Id
    @Column(name = "EVENT_ID", length = 40)
    public String eventId;

    @Column(name = "OCCURRED_AT")
    public Instant occurredAt = Instant.now();

    @Column(name = "OPERATOR", length = 60)
    public String operator;

    @Column(name = "ACTION", length = 60)
    public String action;

    @Column(name = "ENTITY_TYPE", length = 40)
    public String entityType;

    @Column(name = "ENTITY_ID", length = 60)
    public String entityId;

    @Column(name = "DETAIL", length = 500)
    public String detail;

    public static AuditEntity of(String operator, String action, String entityType, String entityId, String detail) {
        AuditEntity entity = new AuditEntity();
        entity.eventId = java.util.UUID.randomUUID().toString();
        entity.operator = operator;
        entity.action = action;
        entity.entityType = entityType;
        entity.entityId = entityId;
        entity.detail = detail;
        return entity;
    }
}
