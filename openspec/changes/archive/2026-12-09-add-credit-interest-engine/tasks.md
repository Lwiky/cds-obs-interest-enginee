# Tasks

## 1. Specification pack

- [x] 1.1 Write `docs/spec/requirements.md`, `domain-model.md`, `decisions.md` and `traceability.md`; verify every FR-01…FR-11 maps to at least one TC and one Gherkin scenario
- [x] 1.2 Write `docs/spec/openapi.yaml` (OpenAPI 3.1) covering every endpoint; verify it parses (16 paths, 23 schemas) and is copied into the service resources
- [x] 1.3 Write Gherkin features under `docs/spec/acceptance/` for categories A–E, NCI and ledger; verify each scenario states WHEN/THEN

## 2. Backend scaffolding (TDD red)

- [x] 2.1 Create `backend/pom.xml` (Spring Boot 3.5.6, `release=21`, web, data-jpa, validation, test, h2); verify `mvn -q compile` succeeds
- [x] 2.2 Implement `Precision` trunc14/trunc5/round2 and verify unit tests cover positive and negative truncation
- [x] 2.3 Define `GoldenFixtures` for all 26 scenarios and verify the registry reports 26 entries
- [x] 2.4 Write the golden oracle suite `GoldenScenarioTest` (33 parameterised calculation cases) asserting documented oracles; verify the whole suite passes

## 3. Calculation core (TDD green)

- [x] 3.1 Implement `DayCountConvention` A/B/C/E incl. Method A analytic path; verify TC-012 stored 500.00000 and TC-013 leap/non-leap
- [x] 3.2 Implement `TierMatrixResolver` + `SchemeValidator`; verify boundary inclusivity, `TIER_GAP` and `FLOOR_GT_CAP` tests
- [x] 3.3 Implement `TierSlicer` straight/multi-step; verify TC-001 and TC-002
- [x] 3.4 Implement `RateCompositionService` 4-layer with fixing fallback; verify TC-006, TC-009, TC-026, TC-025
- [x] 3.5 Implement `InterestCalculator` simple/compound with interval splitting; verify TC-003, TC-015, TC-016
- [x] 3.6 Implement `ConfigurationService` scheme precedence and expiry via `SchemeProvider`; verify TC-007, TC-008, TC-011
- [x] 3.7 Implement NCI branch and negative-balance routing; verify TC-017, TC-018, TC-019, TC-021
- [x] 3.8 Run full golden suite; verify 33/33 calculation cases pass

## 4. Ledger and operations

- [x] 4.1 Implement `LedgerService`, repositories and reconciliation record; verify roll-forward and TC-024
- [x] 4.2 Implement `AdjustmentService` with deterministic idempotency keys; verify TC-022 delta +20.54794 and TC-023 zero duplicates
- [x] 4.3 Implement `CapitalizationService` and posting instructions; verify single instruction and reset to 0.00000
- [x] 4.4 Implement `AuditService`; verify audit event written for adjustment and capitalization

## 5. REST API and seeding

- [x] 5.1 Implement controllers, DTOs and `ApiExceptionHandler` with problem+json codes; verify through `@SpringBootTest` integration slices
- [x] 5.2 Implement idempotent `GoldenDataSeeder`; verify restart does not duplicate rows
- [x] 5.3 Add `@SpringBootTest` integration tests over H2; verify calculate/eod/ledger/adjust/capitalize round-trips
- [x] 5.4 Serve `openapi.yaml` and `/scenarios`; verify `curl` returns 26 presets and a valid contract

## 6. React console

- [x] 6.1 Scaffold Vite/React/TS with HSBC theme tokens and layout; verify `npm run build`
- [x] 6.2 Build Calculation Studio with preset/sub-case selectors and full breakdown; verify TC-001 renders 172.60273/172.60
- [x] 6.3 Build Dashboard, Ledger, Adjustments, Postings, Configuration and Audit pages; verify each loads live API data
- [x] 6.4 Write Vitest/RTL tests for formatting, oracle verdict and breakdown rendering; verify 21/21 pass

## 7. Evidence

- [x] 7.1 Write `frontend/e2e/ui_golden.mjs` driving all 31 calculation sub-cases plus 7 console pages; verify 38 PNGs produced
- [x] 7.2 Write `tools/api_golden.py` REST assertions; verify 34/34 PASS against the fresh evidence profile
- [x] 7.3 Write `tools/build_report.py` and generate the workbook; verify 5 sheets and 38 embedded images

## 8. Delivery

- [x] 8.1 Write README runbook and results table; verify commands reproduce the build from clean
- [x] 8.2 Run final clean verification (backend, frontend, E2E, report) and archive the OpenSpec change; verify `openspec doctor` clean
