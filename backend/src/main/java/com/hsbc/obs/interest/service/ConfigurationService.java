package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.calc.SchemeProvider;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.domain.pricing.Fixing;
import com.hsbc.obs.interest.domain.pricing.FixingProvider;
import com.hsbc.obs.interest.domain.tier.SchemeValidator;
import com.hsbc.obs.interest.persistence.AccountProfileRepository;
import com.hsbc.obs.interest.persistence.FixingRepository;
import com.hsbc.obs.interest.persistence.SchemeRepository;
import com.hsbc.obs.interest.persistence.TierCellRepository;
import com.hsbc.obs.interest.persistence.entity.AccountProfileEntity;
import com.hsbc.obs.interest.persistence.entity.FixingEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/** FR-01 resolution from configuration plus the fixing adapter for FR-02. */
@Service
@Transactional(readOnly = true)
public class ConfigurationService {

    private final SchemeRepository schemes;
    private final TierCellRepository tiers;
    private final FixingRepository fixings;
    private final AccountProfileRepository profiles;
    private final SchemeValidator validator = new SchemeValidator();

    public ConfigurationService(SchemeRepository schemes, TierCellRepository tiers,
                                FixingRepository fixings, AccountProfileRepository profiles) {
        this.schemes = schemes;
        this.tiers = tiers;
        this.fixings = fixings;
        this.profiles = profiles;
    }

    public SchemeSpec spec(String schemeId) {
        var entity = schemes.findById(schemeId)
                .orElseThrow(() -> new NoSuchElementException("Unknown scheme " + schemeId));
        List<TierCell> cells = tiers.findBySchemeIdOrderByTierIndexAsc(schemeId).stream()
                .map(this::toCell)
                .toList();
        return new SchemeSpec(entity.schemeId, entity.schemeName,
                Enums.CalcMode.valueOf(entity.calcMode),
                Enums.TierMethod.valueOf(entity.tierMethod),
                Enums.DayOption.valueOf(entity.dayOption),
                entity.baseRateCode, entity.marginPct, entity.marginAdditive,
                entity.minRate, entity.maxRate, entity.fallbackRateCode, cells);
    }

    public List<SchemeSpec> allSchemes() {
        return schemes.findAllByOrderBySchemeIdAsc().stream()
                .map(entity -> spec(entity.schemeId))
                .toList();
    }

    public List<com.hsbc.obs.interest.persistence.entity.SchemeEntity> schemeEntities() {
        return schemes.findAllByOrderBySchemeIdAsc();
    }

    public List<com.hsbc.obs.interest.persistence.entity.FixingEntity> fixingEntities() {
        return fixings.findAllByOrderByRateCodeAscFixingDateAsc();
    }

    public List<AccountProfileEntity> accounts() {
        return profiles.findAll();
    }

    public Optional<AccountProfileEntity> profile(String accountId) {
        return profiles.findById(accountId);
    }

    /** Date-independent fixings are stored at this sentinel date, mirroring the fixture provider. */
    public static final LocalDate DEFAULT_FIXING_DATE = LocalDate.of(1900, 1, 1);

    public FixingProvider fixings() {
        return (rateCode, date) -> {
            var exact = fixings.findByRateCodeAndFixingDate(rateCode, date);
            if (exact.isPresent()) {
                return exact.map(this::toFixing);
            }
            return fixings.findByRateCodeAndFixingDate(rateCode, DEFAULT_FIXING_DATE).map(this::toFixing);
        };
    }

    public SchemeValidator.Report validation(String schemeId) {
        return validator.validate(spec(schemeId));
    }

    public SchemeProvider providerFor(String accountId, String simulationSchemeId) {
        return (id, date) -> resolve(id, date, simulationSchemeId);
    }

    /** FR-01 precedence: override, tier override, segment, product default. */
    public SchemeProvider.Resolved resolve(String accountId, LocalDate date, String simulationSchemeId) {
        List<CalculationResult.ResolutionStep> steps = new ArrayList<>();

        if (simulationSchemeId != null && !simulationSchemeId.isBlank()) {
            steps.add(new CalculationResult.ResolutionStep("SIMULATION_OVERRIDE", simulationSchemeId,
                    true, "explicit scheme selected for this calculation"));
            steps.add(new CalculationResult.ResolutionStep("ACCOUNT_SCHEME_OVERRIDE", accountId,
                    false, "superseded by explicit selection"));
            steps.add(new CalculationResult.ResolutionStep("ACCOUNT_TIER_OVERRIDE", accountId,
                    false, "superseded by explicit selection"));
            steps.add(new CalculationResult.ResolutionStep("PRODUCT_DEFAULT_SCHEME", accountId,
                    false, "superseded by explicit selection"));
            return new SchemeProvider.Resolved(spec(simulationSchemeId),
                    new CalculationResult.Resolution("SIMULATION_OVERRIDE", steps));
        }

        AccountProfileEntity profile = profiles.findById(accountId).orElse(null);
        String chosen = null;
        String winner = null;

        if (profile != null && profile.schemeOverrideId != null && !profile.schemeOverrideId.isBlank()) {
            boolean valid = (profile.overrideFromDate == null || !date.isBefore(profile.overrideFromDate))
                    && (profile.overrideToDate == null || !date.isAfter(profile.overrideToDate));
            steps.add(new CalculationResult.ResolutionStep("ACCOUNT_SCHEME_OVERRIDE",
                    profile.schemeOverrideId, valid,
                    valid ? "override active for " + date : "outside override validity window"));
            if (valid) {
                chosen = profile.schemeOverrideId;
                winner = "ACCOUNT_SCHEME_OVERRIDE";
            }
        } else {
            steps.add(new CalculationResult.ResolutionStep("ACCOUNT_SCHEME_OVERRIDE",
                    "-", false, "no active account scheme override"));
        }

        boolean tierOverride = chosen != null && spec(chosen).cells().stream()
                .anyMatch(cell -> cell.sourceRateCode() != null
                        && !cell.sourceRateCode().startsWith("ABS:"));
        steps.add(new CalculationResult.ResolutionStep("ACCOUNT_TIER_OVERRIDE", accountId,
                tierOverride, tierOverride
                        ? "tier-level source rate override configured"
                        : "no tier override on the resolved scheme"));

        if (chosen == null && profile != null && profile.segmentSchemeId != null
                && !profile.segmentSchemeId.isBlank()) {
            chosen = profile.segmentSchemeId;
            winner = "CUSTOMER_SEGMENT_SCHEME";
            steps.add(new CalculationResult.ResolutionStep("CUSTOMER_SEGMENT_SCHEME",
                    profile.segmentSchemeId, true, "customer group " + profile.customerGroup));
        } else {
            steps.add(new CalculationResult.ResolutionStep("CUSTOMER_SEGMENT_SCHEME",
                    profile == null ? "-" : String.valueOf(profile.segmentSchemeId),
                    false, chosen == null ? "no segment scheme" : "superseded by override"));
        }

        if (chosen == null) {
            String fallback = profile != null && profile.defaultSchemeId != null
                    ? profile.defaultSchemeId : "SCH-HKD-STD-01";
            chosen = fallback;
            winner = "PRODUCT_DEFAULT_SCHEME";
            steps.add(new CalculationResult.ResolutionStep("PRODUCT_DEFAULT_SCHEME",
                    fallback, true, "product default"));
        } else {
            steps.add(new CalculationResult.ResolutionStep("PRODUCT_DEFAULT_SCHEME",
                    profile == null ? "-" : String.valueOf(profile.defaultSchemeId),
                    false, "superseded by higher precedence"));
        }

        return new SchemeProvider.Resolved(spec(chosen),
                new CalculationResult.Resolution(winner, steps));
    }

    private TierCell toCell(com.hsbc.obs.interest.persistence.entity.TierCellEntity entity) {
        return new TierCell(entity.tierIndex, entity.trbLower, entity.trbUpper,
                entity.balLower, entity.balUpper, entity.sourceRateCode, entity.baseSpread,
                entity.pctVariance, entity.bonusSpread, entity.minRate, entity.maxRate);
    }

    private Fixing toFixing(FixingEntity entity) {
        return new Fixing(entity.rateCode, entity.fixingDate, entity.tenor, entity.bidRate,
                entity.offerRate, entity.appliedRate, entity.status, entity.fallbackRateCode);
    }
}
