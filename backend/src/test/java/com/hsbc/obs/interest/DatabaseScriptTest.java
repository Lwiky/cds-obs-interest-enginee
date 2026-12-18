package com.hsbc.obs.interest;

import org.h2.tools.RunScript;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the database scripts in {@code src/main/resources/db/}:
 * schema.sql + seed.sql must load into an empty H2 database and reproduce the
 * golden fixture row counts.
 */
class DatabaseScriptTest {

    @Test
    @DisplayName("schema.sql and seed.sql load into an empty H2 database with the seeded row counts")
    void loadsSchemaAndSeedIntoEmptyDatabase() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:h2:mem:db_script_check;DB_CLOSE_DELAY=-1", "sa", "");
             Statement st = conn.createStatement()) {

            runScript(conn, "/db/schema.sql");
            runScript(conn, "/db/seed.sql");

            Map<String, Integer> actual = new TreeMap<>();
            java.util.List<String> tables = new java.util.ArrayList<>();
            try (ResultSet rs = st.executeQuery(
                    "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC' ORDER BY TABLE_NAME")) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
            for (String table : tables) {
                try (Statement countStatement = conn.createStatement();
                     ResultSet count = countStatement.executeQuery("SELECT COUNT(*) FROM PUBLIC.\"" + table + "\"")) {
                    count.next();
                    actual.put(table, count.getInt(1));
                }
            }

            assertThat(actual).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "ACCOUNT_INTEREST_PROFILE", 27,
                    "ACCRUAL_RECONCILIATION", 0,
                    "AUDIT_EVENT", 0,
                    "DAILY_ACCRUAL_LEDGER", 2,
                    "INTEREST_ADJUSTMENT_LOG", 1,
                    "INTEREST_POSTING_INSTRUCTION", 0,
                    "INTEREST_SCHEME_DEF", 19,
                    "INTEREST_TIER_MATRIX", 36,
                    "MARKET_RATE_FIXING", 7
            ));

            // Golden spot checks: AUD scheme uses Actual/360 (option B) and the seeded
            // TC-024 accrual is posted against ACC-TC024.
            assertThat(scalar(st,
                    "SELECT DAY_OPTION FROM PUBLIC.INTEREST_SCHEME_DEF WHERE SCHEME_ID = 'SCH-AUD-MSA-01'"))
                    .isEqualTo("B");
            assertThat(scalar(st,
                    "SELECT DEFAULT_SCHEME_ID FROM PUBLIC.ACCOUNT_INTEREST_PROFILE WHERE ACCOUNT_ID = 'ACC-008'"))
                    .isEqualTo("SCH-AUD-MSA-01");
            assertThat(scalar(st,
                    "SELECT COUNT(*) FROM PUBLIC.DAILY_ACCRUAL_LEDGER WHERE ACCOUNT_ID = 'ACC-TC024'"))
                    .isEqualTo("2");
        }
    }

    private static void runScript(Connection conn, String resource) throws Exception {
        try (InputStream in = DatabaseScriptTest.class.getResourceAsStream(resource)) {
            assertThat(in).as("classpath resource %s", resource).isNotNull();
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                RunScript.execute(conn, reader);
            }
        }
    }

    private static String scalar(Statement st, String sql) throws Exception {
        try (ResultSet rs = st.executeQuery(sql)) {
            assertThat(rs.next()).isTrue();
            return rs.getString(1);
        }
    }
}
