package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.FixingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FixingRepository extends JpaRepository<FixingEntity, String> {

    Optional<FixingEntity> findByRateCodeAndFixingDate(String rateCode, LocalDate fixingDate);

    List<FixingEntity> findByRateCodeOrderByFixingDateDesc(String rateCode);

    List<FixingEntity> findAllByOrderByRateCodeAscFixingDateAsc();
}
