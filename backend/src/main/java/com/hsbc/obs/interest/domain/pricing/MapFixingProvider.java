package com.hsbc.obs.interest.domain.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory fixing registry used by the golden fixtures and by seeding-free tests.
 * Keys are {@code code|yyyy-MM-dd}; {@code code|*} is the date-independent default.
 */
public final class MapFixingProvider implements FixingProvider {

    private final Map<String, BigDecimal> rates = new HashMap<>();

    public static MapFixingProvider create() {
        return new MapFixingProvider();
    }

    public MapFixingProvider put(String rateCode, LocalDate date, BigDecimal rate) {
        rates.put(rateCode + "|" + date, rate);
        return this;
    }

    public MapFixingProvider putDefault(String rateCode, BigDecimal rate) {
        rates.put(rateCode + "|*", rate);
        return this;
    }

    /** Immutable snapshot of the registered keys (code|date or code|*). */
    public Map<String, BigDecimal> entries() {
        return Map.copyOf(rates);
    }

    @Override
    public Optional<Fixing> find(String rateCode, LocalDate date) {
        BigDecimal rate = rates.get(rateCode + "|" + date);
        if (rate == null) {
            rate = rates.get(rateCode + "|*");
        }
        return Optional.ofNullable(rate).map(r -> Fixing.of(rateCode, date, r));
    }
}
