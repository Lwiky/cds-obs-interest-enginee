package com.hsbc.obs.interest.domain.calc;

import com.hsbc.obs.interest.domain.daycount.DayCount;
import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.model.PricingResult;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.domain.pricing.FixingProvider;
import com.hsbc.obs.interest.domain.pricing.RateCompositionService;
import com.hsbc.obs.interest.domain.tier.SchemeValidator;
import com.hsbc.obs.interest.domain.tier.TierMatrixResolver;
import com.hsbc.obs.interest.domain.tier.TierSlicer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The FR-01…FR-08 calculation pipeline: resolve → price → day-count → slice → accrue,
 * with multi-day interval splitting when the resolved pricing changes mid-interval.
 */
public final class InterestCalculator {

    private final TierMatrixResolver resolver = new TierMatrixResolver();
    private final TierSlicer slicer = new TierSlicer();
    private final SchemeValidator validator = new SchemeValidator();
    private final RateCompositionService composition = new RateCompositionService();

    private record CellPrice(TierCell cell, PricingResult pricing) {
    }

    private record DayRate(LocalDate date, SchemeSpec scheme, CalculationResult.Resolution resolution,
                           List<CellPrice> prices, BigDecimal basis, String signature) {
    }

    private record Group(LocalDate first, LocalDate last, SchemeSpec scheme,
                         CalculationResult.Resolution resolution, List<CellPrice> prices, BigDecimal basis) {
    }

    private record GroupResult(BigDecimal total, List<CalculationResult.SliceResult> slices, TierCell located,
                               BigDecimal rate, BigDecimal factor, BigDecimal compoundFactor,
                               long days, int denominator) {
    }

    public CalculationResult calculate(CalcRequest request, SchemeProvider provider, FixingProvider fixings) {
        BigDecimal balance = request.dayEndLedgerBalance();
        SchemeProvider.Resolved primary = provider.resolve(request.accountId(), request.calculationDate());
        SchemeSpec scheme = primary.scheme();

        if (balance.signum() < 0) {
            return boundaryResult(request, scheme, primary.resolution(),
                    request.overdraftEligible() ? "ROUTED_TO_DEBIT_ENGINE" : "UNAUTHORIZED_OVERDRAFT_DETECTED");
        }

        validator.requireValid(scheme);

        Set<String> warnings = new LinkedHashSet<>();
        List<DayRate> dayRates = new ArrayList<>();

        for (LocalDate date : accrualDates(request)) {
            SchemeProvider.Resolved resolved = provider.resolve(request.accountId(), date);
            SchemeSpec daily = resolved.scheme();

            List<TierCell> bands = daily.tierMethod() == Enums.TierMethod.STRAIGHT
                    ? List.of(resolver.locate(request.totalRelationshipBalance(), balance, daily.cells()))
                    : resolver.activeBands(request.totalRelationshipBalance(), balance, daily.cells());

            BigDecimal basis = daily.calcMode() == Enums.CalcMode.COMPOUND
                    ? balance.add(request.openingAccruedInterest())
                    : balance;

            List<CellPrice> prices = new ArrayList<>();
            for (TierCell cell : bands) {
                PricingResult pricing = composition.compose(daily, cell, date, fixings);
                if (pricing.fallbackApplied()) {
                    warnings.add("PRIOR_FIXING_APPLIED");
                }
                if (request.nciExemption() && pricing.appliedRate().signum() < 0) {
                    pricing = pricing.withAppliedRate(BigDecimal.ZERO);
                    warnings.add("EXEMPTION_APPLIED");
                }
                prices.add(new CellPrice(cell, pricing));
            }
            dayRates.add(new DayRate(date, daily, resolved.resolution(), prices, basis, signature(daily, prices, basis)));
        }

        List<Group> groups = group(dayRates);
        List<GroupResult> results = groups.stream().map(this::evaluate).toList();

        BigDecimal rawTotal = results.stream()
                .map(GroupResult::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        GroupResult primaryGroup = results.getFirst();
        TierCell located = primaryGroup.located();
        Group firstGroup = groups.getFirst();

        BigDecimal stored = Precision.trunc5(rawTotal);
        BigDecimal display = Precision.round2(rawTotal);
        boolean nci = primaryGroup.rate().signum() < 0 && balance.signum() > 0;
        BigDecimal nciFee = nci ? Precision.round2(stored.abs()) : null;

        List<CalculationResult.Segment> segments = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            Group group = groups.get(i);
            GroupResult result = results.get(i);
            segments.add(new CalculationResult.Segment(group.first(), group.last(),
                    (int) result.days(), result.rate(), result.total()));
        }

        CalculationResult.FactorInfo factorInfo = new CalculationResult.FactorInfo(
                firstGroup.scheme().dayOption().name(),
                primaryGroup.denominator(),
                accrualDates(request).size(),
                primaryGroup.factor().toPlainString(),
                primaryGroup.compoundFactor() == null ? null : primaryGroup.compoundFactor().toPlainString(),
                firstGroup.scheme().calcMode() == Enums.CalcMode.COMPOUND ? request.openingAccruedInterest() : BigDecimal.ZERO);

        CalculationResult.Breakdown breakdown = new CalculationResult.Breakdown(
                primary.resolution(),
                pricingFor(firstGroup, located),
                primaryGroup.slices(),
                factorInfo,
                segments,
                new CalculationResult.Amounts(Precision.plain(rawTotal, 14), stored, display));

        return new CalculationResult(
                request.accountId(),
                request.currency(),
                request.calculationDate(),
                firstGroup.scheme().schemeId(),
                firstGroup.scheme().dayOption(),
                DayCount.denominator(firstGroup.scheme().dayOption(), request.calculationDate()),
                accrualDates(request).size(),
                firstGroup.scheme().tierMethod(),
                firstGroup.scheme().calcMode(),
                primaryGroup.rate(),
                new CalculationResult.LocatedTier(located.index(), located.bandLower(), located.balUpper(), primaryGroup.rate()),
                primaryGroup.factor().toPlainString(),
                Precision.plain(rawTotal, 14),
                stored,
                display,
                nci ? Enums.InterestType.NCI : Enums.InterestType.CREDIT,
                nciFee,
                "BALANCED",
                null,
                List.copyOf(warnings),
                breakdown);
    }

    private GroupResult evaluate(Group group) {
        Enums.DayOption option = group.scheme().dayOption();
        int denominator = DayCount.denominator(option, group.first());
        long days = DayCount.days(option, group.first(), group.last().plusDays(1));

        Map<Integer, PricingResult> pricingByCell = group.prices().stream()
                .collect(Collectors.toMap(cp -> cp.cell().index(), CellPrice::pricing));

        List<TierSlicer.Slice> slices;
        if (group.scheme().tierMethod() == Enums.TierMethod.STRAIGHT) {
            slices = List.of(new TierSlicer.Slice(group.prices().getFirst().cell(), group.basis()));
        } else {
            slices = slicer.slice(group.prices().stream().map(CellPrice::cell).toList(), group.basis());
            if (slices.isEmpty()) {
                slices = List.of(new TierSlicer.Slice(group.prices().getFirst().cell(), BigDecimal.ZERO));
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        List<CalculationResult.SliceResult> sliceResults = new ArrayList<>();
        TierCell located = slices.getFirst().cell();
        BigDecimal locatedRate = pricingByCell.get(located.index()).appliedRate();
        BigDecimal locatedFactor = factor(locatedRate, denominator);
        BigDecimal locatedCompound = null;

        for (TierSlicer.Slice slice : slices) {
            PricingResult pricing = pricingByCell.get(slice.cell().index());
            BigDecimal rate = pricing.appliedRate();
            BigDecimal dailyFactor = factor(rate, denominator);
            BigDecimal amount;

            if (group.scheme().calcMode() == Enums.CalcMode.SIMPLE) {
                amount = option == Enums.DayOption.A
                        ? DayCount.analyticAccrual(slice.balance(), rate, days, denominator)
                        : slice.balance().multiply(BigDecimal.valueOf(days)).multiply(dailyFactor);
            } else {
                BigDecimal compound = compoundFactor(dailyFactor, days);
                amount = slice.balance().multiply(compound, Precision.EXTENDED);
            }

            total = total.add(amount);
            located = slice.cell();
            locatedRate = rate;
            locatedFactor = dailyFactor;
            locatedCompound = group.scheme().calcMode() == Enums.CalcMode.COMPOUND
                    ? compoundFactor(dailyFactor, days) : null;

            sliceResults.add(new CalculationResult.SliceResult(
                    slice.cell().index(),
                    slice.cell().bandLower(),
                    slice.cell().balUpper(),
                    rate,
                    slice.balance(),
                    amount));
        }

        return new GroupResult(total, sliceResults, located, locatedRate, locatedFactor, locatedCompound,
                days, denominator);
    }

    private PricingResult pricingFor(Group group, TierCell located) {
        return group.prices().stream()
                .filter(cp -> cp.cell().index() == located.index())
                .map(CellPrice::pricing)
                .findFirst()
                .orElseGet(() -> group.prices().getFirst().pricing());
    }

    private static BigDecimal factor(BigDecimal rate, int denominator) {
        return Precision.trunc14(Precision.divide(rate, BigDecimal.valueOf(denominator)));
    }

    private static BigDecimal compoundFactor(BigDecimal dailyFactor, long days) {
        BigDecimal grown = BigDecimal.ONE.add(dailyFactor).pow((int) days, Precision.EXTENDED);
        return Precision.trunc14(grown.subtract(BigDecimal.ONE));
    }

    private static String signature(SchemeSpec scheme, List<CellPrice> prices, BigDecimal basis) {
        String rates = prices.stream()
                .map(cp -> cp.pricing().appliedRate().stripTrailingZeros().toPlainString())
                .collect(Collectors.joining(","));
        return scheme.schemeId() + "|" + rates + "|" + basis.stripTrailingZeros().toPlainString();
    }

    private static List<Group> group(List<DayRate> days) {
        List<Group> groups = new ArrayList<>();
        List<DayRate> current = new ArrayList<>();
        for (DayRate day : days) {
            if (!current.isEmpty() && !current.getFirst().signature().equals(day.signature())) {
                groups.add(toGroup(current));
                current = new ArrayList<>();
            }
            current.add(day);
        }
        if (!current.isEmpty()) {
            groups.add(toGroup(current));
        }
        return groups;
    }

    private static Group toGroup(List<DayRate> run) {
        DayRate first = run.getFirst();
        return new Group(first.date(), run.getLast().date(), first.scheme(), first.resolution(),
                first.prices(), first.basis());
    }

    private static List<LocalDate> accrualDates(CalcRequest request) {
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate date = request.calculationDate();
             date.isBefore(request.nextProcessingDate()) && dates.size() < 366;
             date = date.plusDays(1)) {
            dates.add(date);
        }
        if (dates.isEmpty()) {
            dates.add(request.calculationDate());
        }
        return dates;
    }

    private CalculationResult boundaryResult(CalcRequest request, SchemeSpec scheme,
                                             CalculationResult.Resolution resolution, String code) {
        BigDecimal zeroRate = BigDecimal.ZERO;
        PricingResult zeroPricing = new PricingResult("N/A", zeroRate, BigDecimal.ONE, zeroRate,
                zeroRate, zeroRate, zeroRate, zeroRate, zeroRate, null, null, zeroRate, false, false);
        CalculationResult.Breakdown breakdown = new CalculationResult.Breakdown(
                resolution,
                zeroPricing,
                List.of(),
                new CalculationResult.FactorInfo(scheme.dayOption().name(),
                        DayCount.denominator(scheme.dayOption(), request.calculationDate()),
                        0, "0.00000000000000", null, BigDecimal.ZERO),
                List.of(),
                new CalculationResult.Amounts("0.00000000000000",
                        new BigDecimal("0.00000"), new BigDecimal("0.00")));

        return new CalculationResult(
                request.accountId(), request.currency(), request.calculationDate(),
                scheme.schemeId(), scheme.dayOption(),
                DayCount.denominator(scheme.dayOption(), request.calculationDate()),
                0, scheme.tierMethod(), scheme.calcMode(), zeroRate, null,
                "0.00000000000000", "0.00000000000000",
                new BigDecimal("0.00000"), new BigDecimal("0.00"),
                Enums.InterestType.CREDIT, null, "BALANCED", code, List.of(code), breakdown);
    }
}
