package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.ReconciliationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReconciliationRepository extends JpaRepository<ReconciliationEntity, String> {

    Optional<ReconciliationEntity> findFirstByAccountIdOrderByBusinessDateDesc(String accountId);

    Optional<ReconciliationEntity> findFirstByAccountIdAndBusinessDate(String accountId, LocalDate businessDate);

    List<ReconciliationEntity> findTop20ByOrderByCreatedAtDesc();

    long countByStatus(String status);
}
