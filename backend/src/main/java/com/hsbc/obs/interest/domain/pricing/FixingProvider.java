package com.hsbc.obs.interest.domain.pricing;

import java.time.LocalDate;
import java.util.Optional;

public interface FixingProvider {

    Optional<Fixing> find(String rateCode, LocalDate date);
}
