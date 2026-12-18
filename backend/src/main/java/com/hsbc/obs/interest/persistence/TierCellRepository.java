package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.TierCellEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TierCellRepository extends JpaRepository<TierCellEntity, String> {
    List<TierCellEntity> findBySchemeIdOrderByTierIndexAsc(String schemeId);

    void deleteBySchemeId(String schemeId);
}
