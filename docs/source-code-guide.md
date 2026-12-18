# Source-code guide

Map of the OBS Credit Interest web system for reviewers. The project is a spec-first (SDD) and
test-first (TDD) implementation: every production class traces back to a requirement in
`docs/spec/requirements.md` through `docs/spec/traceability.md` and the golden cases in
`backend/src/main/java/com/hsbc/obs/interest/fixtures/GoldenFixtures.java`.

| Area | Entry point | What to look at first |
|---|---|---|
| Specification | `docs/spec/requirements.md` | FR-01…FR-11, goals G-01…G-06, OpenAPI 3.1 contract in `docs/spec/openapi.yaml` |
| Backend | `backend/src/main/java/com/hsbc/obs/interest/InterestEngineApplication.java` | `domain/calc/InterestCalculator.java` → `service/CalculationService.java` → `api/CalculationController.java` |
| Frontend | `frontend/src/main.tsx` / `App.tsx` | `src/api/client.ts` → `src/pages/CalculatorPage.tsx` → `src/components/Breakdown.tsx` |
| Database | `backend/src/main/resources/application.yml` | `backend/src/main/resources/db/schema.sql` + `db/seed.sql` (snapshot) and `fixtures/GoldenDataSeeder.java` (runtime seed) |
| End-to-end tests | `tools/run_e2e.sh` | `frontend/e2e/ui_golden.mjs`, `frontend/e2e/workbook_26_ui.mjs`, `tools/api_golden.py`, `tools/run_workbook_26.py` |

## Backend (`backend/`, Java 21, Spring Boot 3.5.6, H2 2.2.224)

Maven coordinates `com.hsbc.obs:interest-engine:1.0.0` (`backend/pom.xml`), port 8091. Package root:
`com.hsbc.obs.interest`.

| Package | Files | Responsibility |
|---|---|---|
| root | `InterestEngineApplication` | Spring Boot entry point |
| `api` | `CalculationController`, `ConfigurationController`, `LedgerController`, `OperationsController`, `PostingController`, `MetaController`, `ApiExceptionHandler` | REST surface `/api/v1/**` (calculate, EOD, ledger, reconciliation, adjustments, postings, schemes, fixings, profiles, dashboard, audit, OpenAPI contract, error mapping) |
| `service` | `CalculationService`, `AdjustmentService`, `CapitalizationService`, `LedgerService`, `ReconciliationService`, `ConfigurationService`, `DashboardService`, `AuditService`, `Idempotency` | Orchestration, persistence of accruals/adjustments/postings, idempotency keys, audit trail |
| `domain.calc` | `InterestCalculator`, `SchemeProvider` | FR-01…FR-08 pipeline: scheme resolution, pricing, tier slicing, day-count factor, accrual, negative/NCI handling |
| `domain.pricing` | `RateCompositionService`, `Fixing`, `FixingProvider`, `MapFixingProvider` | FR-02 four-layer rate composition and fixings |
| `domain.tier` | `TierMatrixResolver`, `TierSlicer`, `SchemeValidator`, `SchemeValidationException` | FR-03/FR-04 2D tier lookup, straight vs multi-step slicing, scheme validation |
| `domain.daycount` | `DayCount` | FR-06 options A (30/360) and B (Actual/365) |
| `domain.precision` | `Precision` | FR-07 `trunc14` factor, `trunc5` stored accrual, half-up 2 dp presentment |
| `domain.model` | `CalcRequest`, `CalculationResult`, `SchemeSpec`, `TierCell`, `PricingResult`, `Enums` | Request/result DTOs and enums (all `BigDecimal`) |
| `persistence` + `persistence.entity` | 9 Spring Data repositories, 9 JPA entities | H2 tables: profiles, schemes, tier matrix, fixings, daily accruals, adjustments, postings, reconciliations, audit |
| `fixtures` | `GoldenFixtures`, `GoldenDataSeeder` | 26 golden scenarios and default data seeded on startup (`obs.seed.enabled`) |
| `config` | `EngineConfig`, `WebConfig` | Bean wiring and loopback CORS |

Tests (`backend/src/test/java/com/hsbc/obs/interest/`):

| Test | Covers |
|---|---|
| `fixtures/GoldenScenarioTest` | 33 parameterised golden calculation cases |
| `api/InterestApiIntegrationTest` | 10 REST integration tests (calculate, EOD split, adjustments, postings, reconciliation, audit and the FR-07/TC-024 assertions) |
| `domain/precision/PrecisionTest` | FR-07 rounding/truncation |
| `domain/daycount/DayCountConventionTest` | FR-06 day-count conventions |
| `domain/pricing/RateCompositionServiceTest` | FR-02 rate composition |
| `domain/tier/TierMatrixTest` | FR-03/FR-04 2D tiering and validation |
| `DatabaseScriptTest` | Loads `db/schema.sql` + `db/seed.sql` into an empty H2 and checks row counts |

Resources (`backend/src/main/resources/`): `application.yml` (file DB `./data/obs`, `ddl-auto: update`),
`application-test.yml`, `application-evidence.yml` (in-memory DB, `create-drop`, seed enabled, used for
fresh-state evidence runs), `openapi.yaml` (copy of the spec contract), `db/` (SQL snapshot).

## Frontend (`frontend/`, React 18, TypeScript 5.7, Vite 6)

Single-page console on port 5180 (`vite.config.ts` sets strict port 5180; `VITE_API_BASE` overrides the
API base, default `http://localhost:8091`).

| Path | Responsibility |
|---|---|
| `src/main.tsx`, `src/App.tsx` | Bootstrap and routes: `/` Dashboard, `/calculate`, `/ledger`, `/adjustments`, `/postings`, `/configuration`, `/audit` |
| `src/api/client.ts` | Fetch wrapper, `ApiError`, base URL resolution |
| `src/api/types.ts` | TypeScript mirrors of the OpenAPI request/response models |
| `src/pages/CalculatorPage.tsx` | Calculation Studio: scenario presets, inputs, applied-rate breakdown, verdict |
| `src/pages/LedgerPage.tsx`, `AdjustmentsPage.tsx`, `PostingsPage.tsx` | Daily accrual ledger + reconciliation, backdated adjustment journal, capitalisation postings |
| `src/pages/ConfigurationPage.tsx`, `DashboardPage.tsx`, `AuditPage.tsx` | Schemes/tiers/fixings, operational summary, audit events |
| `src/components/Breakdown.tsx`, `Layout.tsx`, `ui.tsx`, `HexMark.tsx` | Rate breakdown table, shell/navigation, shared UI primitives, HSBC hex mark |
| `src/lib/evaluate.ts`, `src/lib/format.ts` | Client-side verdict evaluation against golden oracles and formatting helpers |
| `src/styles.css` | HSBC-branded styling |
| `src/**/*.test.ts(x)` | 21 Vitest/RTL tests (formatting, oracle verdict, breakdown component) |

## Database

Runtime:

- `backend/src/main/resources/application.yml` — H2 file database `jdbc:h2:file:./data/obs;AUTO_SERVER=TRUE`,
  Hibernate `ddl-auto: update`, H2 console at `/h2-console`.
- `GoldenDataSeeder` / `GoldenFixtures` — programmatic seed data when `obs.seed.enabled=true`
  (`application-test.yml`, `application-evidence.yml`).
- `persistence.entity` — 9 JPA entities that define the 9 tables.

Committed SQL snapshot (`backend/src/main/resources/db/`):

- `schema.sql` — DDL for the 9 tables (columns, primary keys, unique constraints, index).
- `seed.sql` — golden fixture rows: 27 account profiles, 19 schemes, 36 tier-matrix cells, 7 fixings,
  2 TC-024 accrual rows, 1 TC-024 adjustment.
- `README.md` — how to load and regenerate the scripts; `tools/export_db_scripts.py` re-exports them
  from any running seeded instance with H2 `SCRIPT` and splits DDL from rows.

The SQL files are a snapshot for review and external tooling; the app itself still creates and seeds
its database through Hibernate and the Java seeder.

## End-to-end test scripts

| Script | Purpose | Output |
|---|---|---|
| `tools/run_e2e.sh` | One-command orchestrator: starts the packaged engine with the fresh `evidence` profile plus the Vite console, restarts the engine between stateful suites, runs all runners and rebuilds the workbooks | logs in a temp dir |
| `frontend/e2e/ui_golden.mjs` | Playwright: replays every `/api/v1/scenarios` sub-case in the console, asserts on-screen verdicts, screenshots 7 pages + 31 sub-cases | `evidence/e2e/*.png`, `evidence/ui_results.json` |
| `frontend/e2e/workbook_26_ui.mjs` | Playwright: 26-case UI evidence (calculations, TC-022/023 adjustment replays, TC-024 capitalisation) | `evidence/workbook_26/*.png`, `evidence/workbook_26_ui.json` |
| `tools/api_golden.py` | REST golden runner: compares live responses against documented oracles, exercises backdated adjustment idempotent replay and capitalisation roll-forward | `evidence/api_results.json` |
| `tools/run_workbook_26.py` | Executes the supplied 26 test cases from `OBS_Credit_Interest_Calculation_26_Test_Case_Evidences.xlsx` against the live API | `evidence/workbook_26_results.json` |
| `tools/build_report.py` | Builds the Excel evidence workbook from the REST + UI results (38 embedded thumbnails) | `evidence/OBS_Credit_Interest_Test_Evidence.xlsx` |
| `tools/build_workbook_26_report.py` | Adds live results and 26 screenshots to the source workbook | `OBS_Credit_Interest_Calculation_26_Test_Case_Report.xlsx` |
| `tools/export_db_scripts.py` | Exports `db/schema.sql` + `db/seed.sql` from a running seeded H2 instance | files under `backend/src/main/resources/db/` |
| `tools/build_token_usage_report.py` | Builds the DeepSeek-only, Dec 8–9 token-usage HTML report from a CodeBuddy transcript | `evidence/codebuddy_deepseek_token_usage_report.html` |

Run everything with:

```bash
tools/run_e2e.sh                                # 8091 + 5180
API_PORT=8094 CONSOLE_PORT=5182 tools/run_e2e.sh
```

## Build and test commands

```bash
# Backend (JDK 21+; the build host uses /opt/homebrew/opt/openjdk)
cd backend
JAVA_HOME=/opt/homebrew/opt/openjdk mvn -q test
JAVA_HOME=/opt/homebrew/opt/openjdk mvn -q -DskipTests package

# Frontend
cd frontend
npm install
npm run build
npm test
```

## Documents and reports

- `docs/spec/requirements.md` — FR-01…FR-11 and global principles.
- `docs/spec/domain-model.md` — entities, 7-stage pipeline, precision chain.
- `docs/spec/decisions.md` — architecture decisions D01–D15 and calibrations C-01…C-06.
- `docs/spec/traceability.md` — requirement → golden case → automated test → UI surface.
- `docs/spec/openapi.yaml` — OpenAPI 3.1 contract (mirrored into backend resources).
- `docs/spec/acceptance/*.feature` — Gherkin acceptance features for categories A–E, NCI and ledger.
- `openspec/` — merged capability specs and the archived change `2026-12-09-add-credit-interest-engine`.
- `evidence/OBS_Credit_Interest_Test_Evidence.xlsx` — golden evidence workbook with screenshots.
- `OBS_Credit_Interest_Calculation_26_Test_Case_Report.xlsx` — 26-case execution report.
- `evidence/codebuddy_deepseek_token_usage_report.html` — build token-usage and tool-call report.
