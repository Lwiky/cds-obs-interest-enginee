package com.hsbc.obs.interest.fixtures;

import com.hsbc.obs.interest.domain.calc.SchemeProvider;
import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.domain.pricing.MapFixingProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The 26 golden scenarios from FRD §5, plus the schemes and fixings they need.
 * This is the single source of truth shared by the JUnit suite, the seeder,
 * the UI presets and the E2E runners.
 */
public final class GoldenFixtures {

    public enum Kind {
        CALCULATION, ADJUSTMENT, CAPITALIZATION
    }

    public record Expectation(BigDecimal stored, BigDecimal display, String dailyFactor,
                              BigDecimal appliedRate, Enums.InterestType interestType,
                              BigDecimal nciFee, String exceptionCode, String ruleAssertion) {
    }

    public record OpsSpec(LocalDate valueDate, LocalDate postingDate, BigDecimal deltaBalance, String reasonCode,
                          BigDecimal opening, BigDecimal accruals, BigDecimal adjustments, BigDecimal capitalized,
                          BigDecimal expectedDelta, BigDecimal expectedClosing, int replayedDays) {
    }

    public record Case(String label, Kind kind, CalcRequest request, Map<LocalDate, String> schedule,
                       Expectation expected, OpsSpec ops) {
    }

    public record Scenario(String id, String title, String category, String requirement,
                           String description, String uiPage, List<Case> cases) {
    }

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    /** Scheme registry keyed by scheme id. */
    public static final Map<String, SchemeSpec> SCHEMES = new LinkedHashMap<>();
    /** Documented 1e-5 deviations, with arithmetic proof in docs/spec/decisions.md (C-02). */
    public static final Map<String, BigDecimal> STORED_TOLERANCES = Map.of();

    /** Fixings used by every fixture; USDTD2 is deliberately missing on some dates (TC-025). */
    public static final MapFixingProvider FIXINGS = MapFixingProvider.create();

    private static final List<Scenario> SCENARIOS = new ArrayList<>();

    private GoldenFixtures() {
    }

    static {
        defineSchemes();
        defineFixings();
        defineScenarios();
    }

    public static List<Scenario> scenarios() {
        return List.copyOf(SCENARIOS);
    }

    public static MapFixingProvider fixings() {
        return FIXINGS;
    }

    public static Scenario scenario(String id) {
        return SCENARIOS.stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown scenario " + id));
    }

    public static SchemeProvider providerFor(Case scenarioCase) {
        return (accountId, date) -> {
            String schemeId = scenarioCase.schedule() == null ? null : scenarioCase.schedule().get(date);
            if (schemeId == null && scenarioCase.request() != null) {
                schemeId = scenarioCase.request().schemeCode();
            }
            SchemeSpec spec = SCHEMES.get(schemeId);
            if (spec == null) {
                throw new IllegalStateException("Unknown scheme " + schemeId + " for " + accountId + " on " + date);
            }
            return new SchemeProvider.Resolved(spec,
                    SchemeProvider.fixed(spec).resolve(accountId, date).resolution());
        };
    }

    // ------------------------------------------------------------------ schemes

    private static void defineSchemes() {
        put(straight("SCH-HKD-STD-01", "HKD standard straight", Enums.DayOption.C, "ABS:0.0", null, null,
                List.of(b(1, "0", "99999.99", "ABS:0.04"),
                        b(2, "100000", "299999.99", "ABS:0.05"),
                        b(3, "300000", "499999.99", "ABS:0.07"),
                        b(4, "500000", null, "ABS:0.09"))));

        put(multi("SCH-HKD-MULTI-01", "HKD multi-step simple", Enums.DayOption.C, "ABS:0.0", null, null,
                List.of(b(1, "0", "99999.99", "ABS:0.04"),
                        b(2, "100000", "299999.99", "ABS:0.05"),
                        b(3, "300000", "499999.99", "ABS:0.07"),
                        b(4, "500000", null, "ABS:0.09"))));

        put(new SchemeSpec("SCH-HKD-COMP-01", "HKD multi-step compound",
                Enums.CalcMode.COMPOUND, Enums.TierMethod.MULTI_STEP, Enums.DayOption.C, "ABS:0.0",
                BigDecimal.ZERO, ZERO, null, null, null,
                List.of(b(1, "0", "99999.99", "ABS:0.04"),
                        b(2, "100000", "299999.99", "ABS:0.05"),
                        b(3, "300000", null, "ABS:0.07"))));

        put(straight("SCH-CNY-ESSA-2D", "ESSA CNY 2D", Enums.DayOption.B, "CNYTDR", null, null,
                List.of(quad(1, "0", "999999.99", "0", "4999.99", "-1", "0"),
                        quad(2, "0", "999999.99", "5000", null, "0", "0"),
                        quad(3, "1000000", null, "0", "4999.99", "-1", "0.0001"),
                        quad(4, "1000000", null, "5000", null, "0", "0.0001"))));

        put(straight("SCH-HKD-STAFF-01", "Staff salary preferential", Enums.DayOption.C, "BRHKD0", null, null,
                List.of(b(1, "0", "4999999.99", null, "0.01", "0", "0"),
                        b(2, "5000000", null, null, "0", "0", "0"))));

        put(new SchemeSpec("SCH-AUD-MSA-01", "AUD MSA four tier", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.B, "ONAUBD",
                BigDecimal.ZERO, ZERO, ZERO, null, null,
                List.of(b(1, "0", "499999.99", null, "-0.0275", "0", "0"),
                        b(2, "500000", "1499999.99", "AUDTD2", "-0.025", "0", "0"),
                        b(3, "1500000", "2999999.99", null, "-0.02", "0", "0"),
                        b(4, "3000000", null, null, "-0.01", "0", "0"))));

        put(new SchemeSpec("SCH-USD-EMSA-01", "EMSA USD layered", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.B, "USDTD2",
                new BigDecimal("-0.1"), ZERO, null, null, null,
                List.of(new TierCell(1, ZERO, null, ZERO, null, null, new BigDecimal("-0.0017"), ZERO, ZERO,
                        new BigDecimal("0.00001"), new BigDecimal("0.001")))));

        put(new SchemeSpec("SCH-USD-CORP-01", "Corporate USD", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.B, "USDEMD",
                BigDecimal.ZERO, ZERO, null, null, null,
                List.of(b(1, "0", "19999999.99", null, "-0.0007271", "0", "0", "0.00001"),
                        b(2, "20000000", "49999999.99", null, "-0.0013", "0", "0", "0.00001"),
                        b(3, "50000000", null, null, "-0.0009", "0", "0", "0.00001"))));

        put(straight("CIRCCCL07", "Promotional 6%", Enums.DayOption.C, "ABS:0.06", null, null,
                List.of(b(1, "0", null, null))));
        put(straight("CIRCCCL00", "Product default 4%", Enums.DayOption.C, "ABS:0.04", null, null,
                List.of(b(1, "0", null, null))));

        put(straight("SCH-HKD-A-30", "Method A 30/360", Enums.DayOption.A, "ABS:0.06", null, null,
                List.of(b(1, "0", null, null))));
        put(straight("SCH-HKD-C-05", "Method C 5%", Enums.DayOption.C, "ABS:0.05", null, null,
                List.of(b(1, "0", null, null))));
        put(straight("SCH-GBP-E-01", "Method E 4.5%", Enums.DayOption.E, "ABS:0.045", null, null,
                List.of(b(1, "0", null, null))));

        put(straight("SCH-SPLIT-FRI", "Weekend split Friday", Enums.DayOption.C, "ABS:0.04", null, null,
                List.of(b(1, "0", null, null))));
        put(straight("SCH-SPLIT-SAT", "Weekend split Saturday", Enums.DayOption.C, "ABS:0.05", null, null,
                List.of(b(1, "0", null, null))));

        put(straight("SCH-EUR-NCI", "EUR negative credit", Enums.DayOption.C, "ABS:-0.005", null, null,
                List.of(b(1, "0", null, null))));
        put(straight("SCH-EUR-NCI-FLOOR", "EUR negative credit floored", Enums.DayOption.C, "ABS:-0.005",
                ZERO, null, List.of(b(1, "0", null, null))));

        put(new SchemeSpec("SCH-HKD-CAP-01", "HKD capped", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.C, "ABS:0.0475",
                BigDecimal.ZERO, ZERO, null, new BigDecimal("0.06"), null,
                List.of(b(1, "0", null, null, "0.015", "0", "0"))));

        put(new SchemeSpec("SCH-USD-FALLBACK", "USD fallback fixing", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.B, "USDTD2",
                ZERO, ZERO, null, null, "USDTDR", List.of(b(1, "0", null, null))));
    }

    private static void defineFixings() {
        FIXINGS.putDefault("CNYTDR", new BigDecimal("0.0025"));
        FIXINGS.putDefault("BRHKD0", new BigDecimal("0.00001"));
        FIXINGS.putDefault("ONAUBD", new BigDecimal("0.02575"));
        FIXINGS.putDefault("AUDTD2", new BigDecimal("0.025034"));
        FIXINGS.put("USDTD2", LocalDate.of(2026, 3, 2), new BigDecimal("0.000819"));
        FIXINGS.putDefault("USDEMD", new BigDecimal("0.0007371"));
        FIXINGS.putDefault("USDTDR", new BigDecimal("0.00001"));
    }

    // ------------------------------------------------------------------ scenarios

    private static void defineScenarios() {
        LocalDate d2001 = LocalDate.of(2001, 2, 3);

        add(new Scenario("TC-001", "Straight tiering, simple interest (HKD standard)", "A", "FR-04",
                "HKD 450,000 over 2 days at the located Tier 3 rate of 7% under /365.",
                "calculate", List.of(calc("TC-001",
                        req("ACC-001", "HKD", d2001, "2001-02-05", "450000.00", "450000.00", "1000.00",
                                false, false, "SCH-HKD-STD-01"),
                        exp("172.60273", "172.60", "0.00019178082191", "0.07")))));

        add(new Scenario("TC-002", "Multi-step tiering, simple interest", "A", "FR-04",
                "HKD 450,000 sliced across 4%, 5% and 7% bands for 2 days.",
                "calculate", List.of(calc("TC-002",
                        req("ACC-002", "HKD", d2001, "2001-02-05", "450000.00", "450000.00", "0",
                                false, false, "SCH-HKD-MULTI-01"),
                        exp("134.24657", "134.25", null, "0.07")))));

        add(new Scenario("TC-003", "Multi-step daily compounding with opening accrual", "A", "FR-05",
                "HKD 450,000 plus HKD 1,000 opening accrual compounded for 2 days.",
                "calculate", List.of(calc("TC-003",
                        req("ACC-003", "HKD", d2001, "2001-02-05", "450000.00", "450000.00", "1000.00",
                                false, false, "SCH-HKD-COMP-01"),
                        exp("134.64064", "134.64", null, "0.07")))));

        add(new Scenario("TC-004", "Tier boundary inclusivity", "A", "FR-03",
                "Boundary evaluation at 99,999.99 (Tier 1) versus 100,000.00 (Tier 2).",
                "calculate", List.of(
                        calc("TC-004A",
                                req("ACC-004A", "HKD", d2001, "2001-02-04", "99999.99", "99999.99", "0",
                                        false, false, "SCH-HKD-STD-01"),
                                exp("10.95890", "10.96", "0.00010958904109", "0.04")),
                        calc("TC-004B",
                                req("ACC-004B", "HKD", d2001, "2001-02-04", "100000.00", "100000.00", "0",
                                        false, false, "SCH-HKD-STD-01"),
                                exp("13.69863", "13.70", "0.00013698630136", "0.05")))));

        add(new Scenario("TC-005", "Zero balance", "A", "FR-07",
                "A ledger balance of exactly 0.00 must accrue 0.00000 without error.",
                "calculate", List.of(calc("TC-005",
                        req("ACC-005", "HKD", d2001, "2001-02-04", "0.00", "0.00", "0",
                                false, false, "SCH-HKD-STD-01"),
                        exp("0.00000", "0.00", "0.00010958904109", "0.04")))));

        LocalDate d2026 = LocalDate.of(2026, 3, 2);

        add(new Scenario("TC-006", "2D tier matrix — ESSA CNY four quadrants", "B", "FR-03",
                "TRB < 1M vs >= 1M crossed with balance < 5k vs >= 5k; -100% variance cancels the base rate below 5k.",
                "calculate", List.of(
                        calc("Q4 high TRB / high balance",
                                req("ACC-006", "CNY", d2026, "2026-03-03", "50000.00", "2000000.00", "0",
                                        false, false, "SCH-CNY-ESSA-2D"),
                                exp("0.36111", "0.36", null, "0.0026")),
                        calc("Q1 low TRB / low balance",
                                req("ACC-006", "CNY", d2026, "2026-03-03", "4000.00", "500000.00", "0",
                                        false, false, "SCH-CNY-ESSA-2D"),
                                exp("0.00000", "0.00", null, "0")),
                        calc("Q2 low TRB / high balance",
                                req("ACC-006", "CNY", d2026, "2026-03-03", "50000.00", "500000.00", "0",
                                        false, false, "SCH-CNY-ESSA-2D"),
                                exp("0.34722", "0.35", null, "0.0025")),
                        calc("Q3 high TRB / low balance",
                                req("ACC-006", "CNY", d2026, "2026-03-03", "4000.00", "2000000.00", "0",
                                        false, false, "SCH-CNY-ESSA-2D"),
                                exp("0.00111", "0.00", null, "0.0001")))));

        add(new Scenario("TC-007", "Staff salary preferential spread", "B", "FR-01",
                "+1.00000% for balances up to HKD 5M on a 0.00100% base; no stacking above 5M.",
                "calculate", List.of(
                        calc("Staff tier 1",
                                req("ACC-007", "HKD", d2026, "2026-03-03", "500000.00", "500000.00", "0",
                                        true, false, "SCH-HKD-STAFF-01"),
                                exp(null, null, null, "0.01001", null, null, null, "appliedRate == 1.00100%")),
                        calc("Staff tier 2",
                                req("ACC-007", "HKD", d2026, "2026-03-03", "6000000.00", "6000000.00", "0",
                                        true, false, "SCH-HKD-STAFF-01"),
                                exp(null, null, null, "0.00001", null, null, null, "appliedRate == 0.00100%")))));

        add(new Scenario("TC-008", "MSA AUD multi-tier with tier-2 source override", "B", "FR-01",
                "AUD 4-tier pricing on ONAUBD 2.575%; Tier 2 substitutes AUDTD2 2.5034% with a -2.50% spread.",
                "calculate", List.of(calc("Tier 2 override",
                        req("ACC-008", "AUD", d2026, "2026-03-03", "1000000.00", "1000000.00", "0",
                                false, false, "SCH-AUD-MSA-01"),
                        exp("0.09444", "0.09", null, "0.000034", null, null, null,
                                "appliedRate == 0.00340%")))));

        add(new Scenario("TC-009", "EMSA USD four-layer pricing with floor", "B", "FR-02",
                "0.08190% x 90% - 0.17000% = -0.09629%, clamped to the USDTDR floor 0.00100%.",
                "calculate", List.of(calc("TC-009",
                        req("ACC-009", "USD", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                false, false, "SCH-USD-EMSA-01"),
                        exp("0.00277", "0.00", null, "0.00001")))));

        add(new Scenario("TC-010", "Corporate USD tiered balance with derived floor", "B", "FR-02",
                "USD 35,000,000 in Tier 2 derives -0.05629% and is floored to 0.00100%.",
                "calculate", List.of(calc("TC-010",
                        req("ACC-010", "USD", d2026, "2026-03-03", "35000000.00", "35000000.00", "0",
                                false, false, "SCH-USD-CORP-01"),
                        exp("0.97222", "0.97", null, "0.00001")))));

        add(new Scenario("TC-011", "Account scheme override and automatic expiry", "B", "FR-01",
                "CIRCCCL07 at 6% on 31 Dec 2026; the default CIRCCCL00 at 4% applies on 1 Jan 2027.",
                "calculate", List.of(
                        calc("Override active",
                                req("ACC-OVR", "HKD", LocalDate.of(2026, 12, 31), "2027-01-01",
                                        "100000.00", "100000.00", "0", false, false, "CIRCCCL07"),
                                exp("16.43835", "16.44", "0.00016438356164", "0.06")),
                        calc("Expired to default",
                                req("ACC-OVR", "HKD", LocalDate.of(2027, 1, 1), "2027-01-02",
                                        "100000.00", "100000.00", "0", false, false, "CIRCCCL00"),
                                exp("10.95890", "10.96", "0.00010958904109", "0.04")))));

        add(new Scenario("TC-012", "Day-count Method A (30/360) full month", "C", "FR-06",
                "HKD 100,000 at 6% for a 30-day month; contractual result is exactly 500.00.",
                "calculate", List.of(calc("TC-012",
                        req("ACC-012", "HKD", LocalDate.of(2026, 1, 1), "2026-01-31",
                                "100000.00", "100000.00", "0", false, false, "SCH-HKD-A-30"),
                        exp("500.00000", "500.00", "0.00016666666666", "0.06")))));

        add(new Scenario("TC-013", "Method C leap-year versus non-leap denominator", "C", "FR-06",
                "Same 5% rate, one day: /365 in 2025 and /366 in 2024.",
                "calculate", List.of(
                        calc("Non-leap 2025",
                                req("ACC-013", "HKD", LocalDate.of(2025, 7, 15), "2025-07-16",
                                        "100000.00", "100000.00", "0", false, false, "SCH-HKD-C-05"),
                                exp("13.69863", "13.70", "0.00013698630136", "0.05")),
                        calc("Leap 2024",
                                req("ACC-013", "HKD", LocalDate.of(2024, 7, 15), "2024-07-16",
                                        "100000.00", "100000.00", "0", false, false, "SCH-HKD-C-05"),
                                exp("13.66120", "13.66", "0.00013661202185", "0.05")))));

        add(new Scenario("TC-014", "Method E fixed denominator in a leap year", "C", "FR-06",
                "GBP 100,000 at 4.5% on 29 Feb 2024 keeps a 365 denominator.",
                "calculate", List.of(calc("TC-014",
                        req("ACC-014", "GBP", LocalDate.of(2024, 2, 29), "2024-03-01",
                                "100000.00", "100000.00", "0", false, false, "SCH-GBP-E-01"),
                        exp("12.32876", "12.33", "0.00012328767123", "0.045")))));

        add(new Scenario("TC-015", "Weekend three-day interval", "C", "FR-06",
                "Friday EOD with next processing date Monday accrues Friday, Saturday and Sunday.",
                "calculate", List.of(calc("TC-015",
                        req("ACC-015", "HKD", LocalDate.of(2021, 11, 5), "2021-11-08",
                                "100000.00", "100000.00", "0", false, false, "SCH-HKD-C-05"),
                        exp("41.09589", "41.10", null, "0.05")))));

        add(new Scenario("TC-016", "Mid-weekend effective rate change interval split", "C", "FR-06",
                "Friday 4% for one day, Saturday-Sunday 5% for two days; the interval splits automatically.",
                "calculate", List.of(calc("TC-016",
                        req("ACC-016", "HKD", LocalDate.of(2021, 11, 5), "2021-11-08",
                                "100000.00", "100000.00", "0", false, false, "SCH-SPLIT-FRI"),
                        Map.of(
                                LocalDate.of(2021, 11, 5), "SCH-SPLIT-FRI",
                                LocalDate.of(2021, 11, 6), "SCH-SPLIT-SAT",
                                LocalDate.of(2021, 11, 7), "SCH-SPLIT-SAT"),
                        exp("38.35616", "38.36", null, "0.04")))));

        add(new Scenario("TC-017", "Standard negative credit interest", "D", "FR-08",
                "EUR 100,000 positive balance at -0.50% for one day; -1.36986 accrual billed as a 1.37 fee.",
                "calculate", List.of(calc("TC-017",
                        req("ACC-017", "EUR", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                false, false, "SCH-EUR-NCI"),
                        new Expectation(new BigDecimal("-1.36986"), new BigDecimal("-1.37"),
                                "-0.00001369863013", new BigDecimal("-0.005"),
                                Enums.InterestType.NCI, new BigDecimal("1.37"), null, null)))));

        add(new Scenario("TC-018", "NCI prevention via minimum rate floor", "D", "FR-08",
                "A derived -0.30% is clamped to 0.00000% by a 0% floor.",
                "calculate", List.of(calc("TC-018",
                        req("ACC-018", "EUR", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                false, false, "SCH-EUR-NCI-FLOOR"),
                        exp("0.00000", "0.00", null, "0")))));

        add(new Scenario("TC-019", "NCI exemption flag enforcement", "D", "FR-08",
                "An exemption flag Y clamps -0.50% to 0 and produces zero accrual.",
                "calculate", List.of(calc("TC-019",
                        req("ACC-019", "EUR", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                false, true, "SCH-EUR-NCI"),
                        exp("0.00000", "0.00", null, "0")))));

        add(new Scenario("TC-020", "Balance sign transition and absolute non-netting", "D", "FR-08",
                "Day 1 positive balance yields an NCI fee; day 2 negative balance is routed to the debit engine.",
                "calculate", List.of(
                        calc("Day 1 positive",
                                req("ACC-020", "EUR", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                        false, false, "SCH-EUR-NCI"),
                                new Expectation(new BigDecimal("-1.36986"), new BigDecimal("-1.37"),
                                        "-0.00001369863013", new BigDecimal("-0.005"),
                                        Enums.InterestType.NCI, new BigDecimal("1.37"), null, null)),
                        calc("Day 2 negative routed",
                                new CalcRequest("ACC-020", "EUR", d2026, LocalDate.of(2026, 3, 3),
                                        new BigDecimal("-20000.00"), new BigDecimal("-20000.00"), ZERO,
                                        false, false, "SCH-EUR-NCI", true),
                                exp("0.00000", "0.00", null, null, null, null,
                                        "ROUTED_TO_DEBIT_ENGINE", null)))));

        add(new Scenario("TC-021", "Non-overdraft negative balance handling", "D", "FR-08",
                "HKD -20,000 without overdraft eligibility produces zero accrual and an unauthorised exception.",
                "calculate", List.of(calc("TC-021",
                        new CalcRequest("ACC-021", "HKD", d2026, LocalDate.of(2026, 3, 3),
                                new BigDecimal("-20000.00"), new BigDecimal("-20000.00"), ZERO,
                                false, false, "SCH-HKD-STD-01", false),
                        exp("0.00000", "0.00", null, null, null, null,
                                "UNAUTHORIZED_OVERDRAFT_DETECTED", null)))));

        add(new Scenario("TC-022", "Backdated deposit delta accrual", "E", "FR-09",
                "HKD 50,000 backdated 3 days at 5% under /365 produces +20.54794 on the posting date.",
                "adjustments", List.of(ops("TC-022", "ACC-022", "2026-03-01", "2026-03-04",
                "50000.00", "BACKDATED_DEPOSIT", new BigDecimal("20.54794"), 3))));

        add(new Scenario("TC-023", "Idempotent recalculation replay protection", "E", "FR-09",
                "Replaying the TC-022 request with the same key posts zero additional adjustments.",
                "adjustments", List.of(ops("TC-023", "ACC-023", "2026-03-01", "2026-03-04",
                "50000.00", "BACKDATED_DEPOSIT", new BigDecimal("20.54794"), 3))));

        add(new Scenario("TC-024", "Accrual roll-forward and capitalization reconciliation", "E", "FR-10",
                "Opening 1,000 + accruals 100 + adjustments 20 - capitalized 1,120 = 0.00000.",
                "ledger", List.of(new Case("TC-024", Kind.CAPITALIZATION, null, null, null,
                new OpsSpec(null, null, null, "PERIOD_CAPITALIZATION",
                        new BigDecimal("1000.00"), new BigDecimal("100.00"), new BigDecimal("20.00"),
                        new BigDecimal("1120.00"), null, new BigDecimal("0.00000"), 0)))));

        add(new Scenario("TC-025", "Missing fixing with configured fallback", "E", "FR-02",
                "USDTD2 missing; the scheme falls back to USDTDR 0.00100% and raises a WARNING.",
                "calculate", List.of(calc("TC-025",
                        req("ACC-025", "USD", LocalDate.of(2026, 3, 9), "2026-03-10", "100000.00", "100000.00", "0",
                                false, false, "SCH-USD-FALLBACK"),
                        exp(null, null, null, "0.00001", null, null, null,
                                "appliedRate == 0.00100% and warning PRIOR_FIXING_APPLIED")))));

        add(new Scenario("TC-026", "Rate plan cap enforcement under combined spread", "E", "FR-02",
                "4.75% + 1.50% = 6.25% is clamped to the 6.00% cap; accrual 16.43835.",
                "calculate", List.of(calc("TC-026",
                        req("ACC-026", "HKD", d2026, "2026-03-03", "100000.00", "100000.00", "0",
                                false, false, "SCH-HKD-CAP-01"),
                        exp("16.43835", "16.44", "0.00016438356164", "0.06")))));
    }

    // ------------------------------------------------------------------ helpers

    private static void put(SchemeSpec spec) {
        SCHEMES.put(spec.schemeId(), spec);
    }

    private static void add(Scenario scenario) {
        SCENARIOS.add(scenario);
    }

    private static SchemeSpec straight(String id, String name, Enums.DayOption option, String base,
                                       BigDecimal floor, BigDecimal cap, List<TierCell> cells) {
        return new SchemeSpec(id, name, Enums.CalcMode.SIMPLE, Enums.TierMethod.STRAIGHT, option, base,
                BigDecimal.ZERO, ZERO, floor, cap, null, cells);
    }

    private static SchemeSpec multi(String id, String name, Enums.DayOption option, String base,
                                    BigDecimal floor, BigDecimal cap, List<TierCell> cells) {
        return new SchemeSpec(id, name, Enums.CalcMode.SIMPLE, Enums.TierMethod.MULTI_STEP, option, base,
                BigDecimal.ZERO, ZERO, floor, cap, null, cells);
    }

    private static TierCell b(int index, String lower, String upper, String source) {
        return b(index, lower, upper, source, "0", "0", "0");
    }

    private static TierCell b(int index, String lower, String upper, String source,
                              String spread, String variance, String bonus) {
        return new TierCell(index, ZERO, null, new BigDecimal(lower),
                upper == null ? null : new BigDecimal(upper), source,
                new BigDecimal(spread), new BigDecimal(variance), new BigDecimal(bonus), null, null);
    }

    private static TierCell b(int index, String lower, String upper, String source,
                              String spread, String variance, String bonus, String floor) {
        return new TierCell(index, ZERO, null, new BigDecimal(lower),
                upper == null ? null : new BigDecimal(upper), source,
                new BigDecimal(spread), new BigDecimal(variance), new BigDecimal(bonus),
                new BigDecimal(floor), null);
    }

    private static TierCell quad(int index, String trbLower, String trbUpper, String balLower, String balUpper,
                                 String variance, String bonus) {
        return new TierCell(index, new BigDecimal(trbLower),
                trbUpper == null ? null : new BigDecimal(trbUpper),
                new BigDecimal(balLower), balUpper == null ? null : new BigDecimal(balUpper),
                null, ZERO, new BigDecimal(variance), new BigDecimal(bonus), ZERO, null);
    }

    private static CalcRequest req(String account, String currency, LocalDate date, String next,
                                   String balance, String trb, String opening,
                                   boolean staff, boolean exempt, String scheme) {
        return new CalcRequest(account, currency, date, LocalDate.parse(next),
                new BigDecimal(balance), new BigDecimal(trb), new BigDecimal(opening),
                staff, exempt, scheme, false);
    }

    private static Case calc(String label, CalcRequest request, Expectation expected) {
        return new Case(label, Kind.CALCULATION, request, null, expected, null);
    }

    private static Case calc(String label, CalcRequest request, Map<LocalDate, String> schedule,
                             Expectation expected) {
        return new Case(label, Kind.CALCULATION, request, schedule, expected, null);
    }

    private static Case ops(String label, String account, String valueDate, String postingDate,
                            String delta, String reason, BigDecimal expectedDelta, int replayedDays) {
        return new Case(label, Kind.ADJUSTMENT, null, null, null,
                new OpsSpec(LocalDate.parse(valueDate), LocalDate.parse(postingDate), new BigDecimal(delta),
                        reason, null, null, null, null, expectedDelta, null, replayedDays));
    }

    private static Expectation exp(String stored, String display, String factor, String rate) {
        return exp(stored, display, factor, rate, null, null, null, null);
    }

    private static Expectation exp(String stored, String display, String factor, String rate,
                                   Enums.InterestType type, BigDecimal fee, String exception, String rule) {
        return new Expectation(stored == null ? null : new BigDecimal(stored),
                display == null ? null : new BigDecimal(display), factor,
                rate == null ? null : new BigDecimal(rate), type, fee, exception, rule);
    }

    /** Scheme used by an adjustment scenario (the replay knows the account's scheme). */
    public static String schemeForAdjustment(String accountId) {
        return SCENARIOS.stream()
                .flatMap(s -> s.cases().stream())
                .filter(c -> c.request() != null && accountId.equals(c.request().accountId()))
                .map(c -> c.request().schemeCode())
                .findFirst()
                .orElse("SCH-HKD-C-05");
    }
}
