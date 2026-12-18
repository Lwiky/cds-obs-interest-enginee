# Proposal

## Why

The OBS Credit Interest Calculation Engine is specified in full (FRD `OBS-ENG-FRD-TEST-2026-V1.0`: 11 functional requirements, 7 relational tables, a JSON calculation contract and 26 golden scenarios) but exists only as documents. There is no executable proof that the specification is implementable, deterministic, or that the 26 documented financial oracles can be reproduced. HSBC operations staff also have no console to simulate a calculation, inspect an accrual position, or reconcile a period.

## What Changes

- Add a **Spring Boot microservice** that implements FR-01…FR-11: scheme resolution, 4-layer pricing, 2D tiering, straight/multi-step methods, simple/daily-compound modes, day-count options A/B/C/E, interval splitting, NCI, backdated deltas, capitalization and roll-forward reconciliation, over H2.
- Add a **React operations console** covering: dashboard, calculation studio with full audit breakdown, accrual ledger, adjustments, postings, configuration and audit trail.
- Publish the **contract pack** (requirements, OpenAPI 3.1, Gherkin acceptance, traceability matrix, decision register) as the single source of truth, and record the change in OpenSpec.
- Add a **golden test harness**: JUnit 5 suite for all 26 scenarios, React component tests, Playwright UI E2E with per-scenario screenshots, and a generated Excel evidence workbook.
- **BREAKING**: none (greenfield).

## Capabilities

### New Capabilities

- `credit-interest-calculation`: deterministic daily credit-interest computation — eligibility/scheme precedence, 4-layer rate composition, 2D tier matrix, straight vs multi-step tiering, simple vs daily compounding, day-count conventions A/B/C/E, multi-day interval splitting, 14/5/2-decimal precision contract, and negative credit interest with boundary routing.
- `accrual-ledger-operations`: persistence and lifecycle of accrual positions — daily accrual ledger, backdated replay with delta adjustments and idempotency, period capitalization and posting instructions, roll-forward reconciliation proof, and the audit trail.
- `interest-operations-console`: the web console behaviour that exposes the engine — golden scenario presets, calculation breakdown, ledger and reconciliation views, adjustment/capitalization actions, configuration validation and dashboard KPIs.

### Modified Capabilities

- None. This is the first capability set for the repository.

## Impact

- New directories: `backend/` (Java 21 / Spring Boot 3.5.6 / H2), `frontend/` (Vite + React + TypeScript), `e2e/`, `tools/`, `docs/spec/`.
- New REST surface under `/api/v1/**` (see `docs/spec/openapi.yaml`).
- New H2 schemas (7 specified tables + reconciliation + audit).
- Build/runtime requirements: JDK 21+, Maven 3.9+, Node 20+.
- No existing code, systems or integrations are modified; GL posting, the overdraft engine and statement rendering remain external by design.
