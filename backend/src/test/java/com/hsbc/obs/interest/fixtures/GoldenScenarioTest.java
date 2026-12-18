package com.hsbc.obs.interest.fixtures;

import com.hsbc.obs.interest.domain.calc.InterestCalculator;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TDD oracle suite: every calculation case in the 26 golden scenarios must reproduce
 * the documented stored accrual, display amount, factor, rate, type and exception.
 */
class GoldenScenarioTest {

    private final InterestCalculator calculator = new InterestCalculator();

    static Stream<Arguments> calculationCases() {
        return GoldenFixtures.scenarios().stream()
                .flatMap(scenario -> scenario.cases().stream()
                        .filter(c -> c.kind() == GoldenFixtures.Kind.CALCULATION)
                        .map(c -> Arguments.of(scenario.id() + " / " + c.label(), scenario, c)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("calculationCases")
    @DisplayName("Golden calculation oracles")
    void reproducesDocumentedOracle(String name, GoldenFixtures.Scenario scenario,
                                    GoldenFixtures.Case scenarioCase) {
        CalculationResult result = calculator.calculate(
                scenarioCase.request(),
                GoldenFixtures.providerFor(scenarioCase),
                GoldenFixtures.fixings());

        GoldenFixtures.Expectation expected = scenarioCase.expected();

        if (expected.stored() != null) {
            var tolerance = GoldenFixtures.STORED_TOLERANCES.get(scenario.id());
            if (tolerance == null) {
                assertThat(result.dailyAccrualStored())
                        .as(name + " stored accrual")
                        .isEqualByComparingTo(expected.stored());
            } else {
                assertThat(result.dailyAccrualStored())
                        .as(name + " stored accrual (documented 1e-5 deviation)")
                        .isCloseTo(expected.stored(), org.assertj.core.api.Assertions.within(tolerance));
            }
        }
        if (expected.display() != null) {
            assertThat(result.displayAmount())
                    .as(name + " display amount")
                    .isEqualByComparingTo(expected.display());
        }
        if (expected.dailyFactor() != null) {
            assertThat(result.dailyRateFactor())
                    .as(name + " daily factor")
                    .isEqualTo(expected.dailyFactor());
        }
        if (expected.appliedRate() != null) {
            assertThat(result.appliedRate())
                    .as(name + " applied rate")
                    .isEqualByComparingTo(expected.appliedRate());
        }
        if (expected.interestType() != null) {
            assertThat(result.interestType())
                    .as(name + " interest type")
                    .isEqualTo(expected.interestType());
        }
        if (expected.nciFee() != null) {
            assertThat(result.nciFee())
                    .as(name + " NCI fee")
                    .isEqualByComparingTo(expected.nciFee());
        }
        if (expected.exceptionCode() != null) {
            assertThat(result.exceptionCode())
                    .as(name + " exception code")
                    .isEqualTo(expected.exceptionCode());
        }
        if (expected.ruleAssertion() != null && expected.ruleAssertion().contains("PRIOR_FIXING_APPLIED")) {
            assertThat(result.warnings()).contains("PRIOR_FIXING_APPLIED");
        }

        assertThat(result.rawCalculatedAmount()).as(name + " raw amount").isNotBlank();
        assertThat(result.reconciliationStatus()).as(name + " reconciliation").isEqualTo("BALANCED");
    }

    @Test
    @DisplayName("Registry contains exactly the 26 specified scenarios")
    void registryCoversAllTwentySixScenarios() {
        List<GoldenFixtures.Scenario> scenarios = GoldenFixtures.scenarios();

        assertThat(scenarios).hasSize(26);
        assertThat(scenarios).extracting(GoldenFixtures.Scenario::id)
                .containsExactly(
                        "TC-001", "TC-002", "TC-003", "TC-004", "TC-005",
                        "TC-006", "TC-007", "TC-008", "TC-009", "TC-010", "TC-011",
                        "TC-012", "TC-013", "TC-014", "TC-015", "TC-016",
                        "TC-017", "TC-018", "TC-019", "TC-020", "TC-021",
                        "TC-022", "TC-023", "TC-024", "TC-025", "TC-026");

        assertThat(scenarios.stream().map(GoldenFixtures.Scenario::category).collect(Collectors.toSet()))
                .containsExactlyInAnyOrder("A", "B", "C", "D", "E");

        assertThat(scenarios).allSatisfy(s -> {
            assertThat(s.cases()).as(s.id() + " has cases").isNotEmpty();
            assertThat(s.requirement()).as(s.id() + " maps to a requirement").startsWith("FR-");
        });
    }

    @Test
    @DisplayName("Every scheme referenced by a scenario is registered")
    void everyReferencedSchemeExists() {
        GoldenFixtures.scenarios().forEach(scenario -> scenario.cases().forEach(scenarioCase -> {
            if (scenarioCase.request() != null) {
                assertThat(GoldenFixtures.SCHEMES)
                        .as(scenario.id() + " scheme")
                        .containsKey(scenarioCase.request().schemeCode());
            }
            if (scenarioCase.schedule() != null) {
                scenarioCase.schedule().values()
                        .forEach(id -> assertThat(GoldenFixtures.SCHEMES).containsKey(id));
            }
        }));
    }
}
