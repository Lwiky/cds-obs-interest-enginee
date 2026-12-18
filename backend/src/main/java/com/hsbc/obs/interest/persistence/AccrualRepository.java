package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AccrualRepository extends JpaRepository<AccrualEntity, String> {

    List<AccrualEntity> findByAccountIdOrderByAccrualDateAsc(String accountId);

    Optional<AccrualEntity> findByAccountIdAndAccrualDateAndInterestType(
            String accountId, LocalDate accrualDate, String interestType);

    List<AccrualEntity> findByAccountIdAndAccrualDateBetweenOrderByAccrualDateAsc(
            String accountId, LocalDate from, LocalDate to);

    List<AccrualEntity> findByAccountIdAndAccrualDateLessThanOrderByAccrualDateAsc(
            String accountId, LocalDate date);

    Optional<AccrualEntity> findFirstByAccountIdOrderByAccrualDateDesc(String accountId);

    @Query("select coalesce(sum(a.accruedAmount), 0) from AccrualEntity a "
            + "where a.accountId = :accountId and a.accrualDate < :date")
    BigDecimal sumBefore(String accountId, LocalDate date);

    @Query("select coalesce(sum(a.accruedAmount), 0) from AccrualEntity a where a.accountId = :accountId")
    BigDecimal sumAll(String accountId);

    @Query("select coalesce(sum(a.accruedAmount), 0) from AccrualEntity a "
            + "where a.accountId = :accountId and a.accrualDate between :from and :to")
    BigDecimal sumBetween(String accountId, LocalDate from, LocalDate to);

    @Query("select coalesce(sum(a.accruedAmount), 0) from AccrualEntity a where a.interestType = :type")
    BigDecimal sumByType(String type);

    @Query("select count(distinct a.accountId) from AccrualEntity a")
    long countDistinctAccounts();
}
