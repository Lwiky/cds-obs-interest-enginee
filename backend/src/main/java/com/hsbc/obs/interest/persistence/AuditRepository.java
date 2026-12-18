package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.AuditEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditRepository extends JpaRepository<AuditEntity, String> {
    List<AuditEntity> findTop100ByOrderByOccurredAtDesc();
}
