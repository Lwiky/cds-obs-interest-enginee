package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.PostingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PostingRepository extends JpaRepository<PostingEntity, String> {

    Optional<PostingEntity> findByIdempotencyKey(String idempotencyKey);

    List<PostingEntity> findByAccountIdOrderByPeriodStartDesc(String accountId);

    List<PostingEntity> findAllByOrderByCreatedAtDesc();

    List<PostingEntity> findByAccountIdAndPostingTypeAndPeriodEndLessThan(
            String accountId, String postingType, LocalDate date);

    @Query("select coalesce(sum(p.totalInterest), 0) from PostingEntity p "
            + "where p.accountId = :accountId and p.postingType = :type")
    BigDecimal sumByAccountAndType(String accountId, String type);
}
