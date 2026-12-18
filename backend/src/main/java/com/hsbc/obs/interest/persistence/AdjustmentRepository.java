package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.AdjustmentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AdjustmentRepository extends JpaRepository<AdjustmentEntity, String> {

    Optional<AdjustmentEntity> findByIdempotencyKey(String idempotencyKey);

    List<AdjustmentEntity> findByAccountIdOrderByPostingDateAsc(String accountId);

    List<AdjustmentEntity> findAllByOrderByPostingDateDesc();

    List<AdjustmentEntity> findByAccountIdAndPostingDateBetween(
            String accountId, LocalDate from, LocalDate to);

    List<AdjustmentEntity> findByAccountIdAndPostingDateLessThan(String accountId, LocalDate date);

    @Query("select coalesce(sum(a.deltaAmount), 0) from AdjustmentEntity a "
            + "where a.accountId = :accountId and a.postingDate < :date")
    BigDecimal sumBefore(String accountId, LocalDate date);

    @Query("select coalesce(sum(a.deltaAmount), 0) from AdjustmentEntity a where a.accountId = :accountId")
    BigDecimal sumAll(String accountId);

    @Query("select coalesce(sum(a.deltaAmount), 0) from AdjustmentEntity a "
            + "where a.accountId = :accountId and a.postingDate between :from and :to")
    BigDecimal sumBetween(String accountId, LocalDate from, LocalDate to);
}
