package com.hsbc.obs.interest.persistence;

import com.hsbc.obs.interest.persistence.entity.AccountProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountProfileRepository extends JpaRepository<AccountProfileEntity, String> {
}
