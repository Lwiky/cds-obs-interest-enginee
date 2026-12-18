package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.SchemeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SchemeRepository extends JpaRepository<SchemeEntity, String> {
    List<SchemeEntity> findAllByOrderBySchemeIdAsc();
}
