package com.hsbc.obs.interest.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end HTTP + H2 verification of the published contract. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InterestApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper mapper;

    private JsonNode postJson(String path, String json) throws Exception {
        String body = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }

    private JsonNode getJson(String path) throws Exception {
        String body = mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }

    @Test
    @DisplayName("Health and the 26-scenario registry are exposed")
    void healthAndScenarios() throws Exception {
        assertThat(getJson("/api/v1/health").get("status").asText()).isEqualTo("UP");

        JsonNode scenarios = getJson("/api/v1/scenarios");
        assertThat(scenarios.get("count").asInt()).isEqualTo(26);
        assertThat(scenarios.get("scenarios").get(0).get("id").asText()).isEqualTo("TC-001");
    }

    @Test
    @DisplayName("TC-001 calculates the documented oracle over HTTP")
    void calculatesGoldenOracle() throws Exception {
        JsonNode result = postJson("/api/v1/interest/calculate", """
                {
                  "accountId": "ACC-001", "currency": "HKD",
                  "calculationDate": "2001-02-03", "nextProcessingDate": "2001-02-05",
                  "dayEndLedgerBalance": 450000.00, "totalRelationshipBalance": 450000.00,
                  "openingAccruedInterest": 1000.00,
                  "schemeCode": "SCH-HKD-STD-01"
                }
                """);

        assertThat(result.get("dailyAccrualStored").decimalValue()).isEqualByComparingTo("172.60273");
        assertThat(result.get("displayAmount").decimalValue()).isEqualByComparingTo("172.60");
        assertThat(result.get("dailyRateFactor").asText()).isEqualTo("0.00019178082191");
        assertThat(result.get("locatedTier").get("tierIndex").asInt()).isEqualTo(3);
        assertThat(result.get("breakdown").get("pricing").get("appliedRate").decimalValue())
                .isEqualByComparingTo("0.07");
        assertThat(result.get("breakdown").get("resolution").get("winner").asText())
                .isEqualTo("SIMULATION_OVERRIDE");
    }

    @Test
    @DisplayName("TC-016 weekend schedule splits the interval over the REST contract")
    void scheduleSplitsInterval() throws Exception {
        JsonNode result = postJson("/api/v1/interest/calculate", """
                {
                  "accountId": "ACC-016", "currency": "HKD",
                  "calculationDate": "2021-11-05", "nextProcessingDate": "2021-11-08",
                  "dayEndLedgerBalance": 100000.00, "totalRelationshipBalance": 100000.00,
                  "schemeCode": "SCH-SPLIT-FRI",
                  "schedule": {
                    "2021-11-05": "SCH-SPLIT-FRI",
                    "2021-11-06": "SCH-SPLIT-SAT",
                    "2021-11-07": "SCH-SPLIT-SAT"
                  }
                }
                """);

        assertThat(result.get("dailyAccrualStored").decimalValue()).isEqualByComparingTo("38.35616");
        assertThat(result.get("displayAmount").decimalValue()).isEqualByComparingTo("38.36");
        assertThat(result.get("elapsedDays").asInt()).isEqualTo(3);
        assertThat(result.get("breakdown").get("segments")).hasSize(2);
        assertThat(result.get("breakdown").get("segments").get(1).get("appliedRate").decimalValue())
                .isEqualByComparingTo("0.05");
    }

    @Test
    @DisplayName("EOD persists the accrual and proves the roll-forward")
    void eodPersistsAccrual() throws Exception {
        JsonNode eod = postJson("/api/v1/interest/eod", """
                {
                  "accountId": "ACC-IT-001", "currency": "HKD",
                  "calculationDate": "2026-04-01", "nextProcessingDate": "2026-04-02",
                  "dayEndLedgerBalance": 450000.00, "totalRelationshipBalance": 450000.00,
                  "schemeCode": "SCH-HKD-MULTI-01"
                }
                """);

        assertThat(eod.get("persistedStoredAmount").decimalValue()).isEqualByComparingTo("67.12328");
        assertThat(eod.get("reconciliation").get("status").asText()).isEqualTo("BALANCED");

        JsonNode ledger = getJson("/api/v1/ledger/ACC-IT-001");
        assertThat(ledger.get("accruals")).hasSize(1);
        assertThat(ledger.get("accruals").get(0).get("accruedAmount").decimalValue())
                .isEqualByComparingTo("67.12328");
        assertThat(ledger.get("position").decimalValue()).isEqualByComparingTo("67.12328");
        assertThat(ledger.get("reconciliation").get("residual").decimalValue())
                .isEqualByComparingTo("0.00000");
    }

    @Test
    @DisplayName("TC-022 posts 20.54794 and TC-023 replay is suppressed")
    void backdatedAdjustmentIsIdempotent() throws Exception {
        String json = """
                {
                  "accountId": "ACC-022", "valueDate": "2026-03-01", "postingDate": "2026-03-04",
                  "deltaBalance": 50000.00, "reasonCode": "BACKDATED_DEPOSIT",
                  "idempotencyKey": "IT-TC022"
                }
                """;

        JsonNode first = postJson("/api/v1/adjustments", json);
        assertThat(first.get("adjustment").get("deltaAmount").decimalValue())
                .isEqualByComparingTo("20.54794");
        assertThat(first.get("duplicateSuppressed").asBoolean()).isFalse();
        assertThat(first.get("replayedDays").asInt()).isEqualTo(3);

        JsonNode replay = postJson("/api/v1/adjustments", json);
        assertThat(replay.get("duplicateSuppressed").asBoolean()).isTrue();

        JsonNode journal = getJson("/api/v1/adjustments?accountId=ACC-022");
        assertThat(journal).hasSize(1);
    }

    @Test
    @DisplayName("TC-024 capitalization reconciles 1,120.00 down to zero")
    void capitalizationBalances() throws Exception {
        JsonNode outcome = postJson("/api/v1/postings/capitalize", """
                {
                  "accountId": "ACC-TC024", "periodStart": "2026-02-01", "periodEnd": "2026-02-28",
                  "postingDate": "2026-02-28"
                }
                """);

        assertThat(outcome.get("openingPosition").decimalValue()).isEqualByComparingTo("1000.00000");
        assertThat(outcome.get("accruedInPeriod").decimalValue()).isEqualByComparingTo("100.00000");
        assertThat(outcome.get("adjustmentsInPeriod").decimalValue()).isEqualByComparingTo("20.00000");
        assertThat(outcome.get("capitalizedAmount").decimalValue()).isEqualByComparingTo("1120.00000");
        assertThat(outcome.get("closingPosition").decimalValue()).isEqualByComparingTo("0.00000");
        assertThat(outcome.get("reconciliation").get("status").asText()).isEqualTo("BALANCED");

        JsonNode ledger = getJson("/api/v1/ledger/ACC-TC024");
        assertThat(ledger.get("position").decimalValue()).isEqualByComparingTo("0.00000");
        assertThat(ledger.get("openingPosition").decimalValue()).isEqualByComparingTo("1120.00000");

        JsonNode replay = postJson("/api/v1/postings/capitalize", """
                {
                  "accountId": "ACC-TC024", "periodStart": "2026-02-01", "periodEnd": "2026-02-28"
                }
                """);
        assertThat(replay.get("duplicateSuppressed").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("TC-025 missing fixing uses the configured fallback")
    void missingFixingFallsBack() throws Exception {
        JsonNode result = postJson("/api/v1/interest/calculate", """
                {
                  "accountId": "ACC-025", "currency": "USD",
                  "calculationDate": "2026-03-09", "nextProcessingDate": "2026-03-10",
                  "dayEndLedgerBalance": 100000.00, "totalRelationshipBalance": 100000.00,
                  "schemeCode": "SCH-USD-FALLBACK"
                }
                """);

        assertThat(result.get("appliedRate").decimalValue()).isEqualByComparingTo("0.00001");
        assertThat(result.get("warnings").toString()).contains("PRIOR_FIXING_APPLIED");
    }

    @Test
    @DisplayName("TC-021 negative balance is routed out of the credit engine")
    void negativeBalanceRouted() throws Exception {
        JsonNode result = postJson("/api/v1/interest/calculate", """
                {
                  "accountId": "ACC-021", "currency": "HKD",
                  "calculationDate": "2026-03-02", "nextProcessingDate": "2026-03-03",
                  "dayEndLedgerBalance": -20000.00, "totalRelationshipBalance": -20000.00,
                  "schemeCode": "SCH-HKD-STD-01"
                }
                """);

        assertThat(result.get("exceptionCode").asText()).isEqualTo("UNAUTHORIZED_OVERDRAFT_DETECTED");
        assertThat(result.get("dailyAccrualStored").decimalValue()).isEqualByComparingTo("0.00000");
    }

    @Test
    @DisplayName("Tier matrix is served with deployment validation")
    void tierMatrixValidation() throws Exception {
        JsonNode matrix = getJson("/api/v1/schemes/SCH-HKD-STD-01/tiers");

        assertThat(matrix.get("cells")).hasSize(4);
        assertThat(matrix.get("validation").get("valid").asBoolean()).isTrue();
        assertThat(matrix.get("cells").get(0).get("balUpper").decimalValue())
                .isEqualByComparingTo(new BigDecimal("99999.99"));
    }

    @Test
    @DisplayName("Unknown scheme returns 404")
    void unknownScheme() throws Exception {
        mockMvc.perform(get("/api/v1/schemes/NOPE/tiers"))
                .andExpect(status().isNotFound());
    }
}
