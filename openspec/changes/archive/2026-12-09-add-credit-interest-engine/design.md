# Design

## Context

The FRD is a complete, technology-neutral specification with fixed financial oracles, so the design problem is faithful execution rather than domain discovery. See `proposal.md` for motivation. Constraints that shape the approach: strict decimal arithmetic, immutable history, idempotent posting, four day-count conventions, two tiering methods, and 26 golden cases that must reproduce exactly.

## Goals / Non-Goals

**Goals:**
- One deployable service that owns the whole calculation and accrual lifecycle, with packages that could later become separate services.
- A single source of truth for the 26 fixtures, consumed by the seeder, the JUnit suite, the UI presets and the E2E runners.
- A contract-first API (`docs/spec/openapi.yaml`) that the running service actually serves.

**Non-Goals:**
- Physical GL posting, overdraft calculation, IPS allocation, statement rendering, authentication, FX, and 10M-account throughput benchmarking.

## Decisions

1. **Single Spring Boot service, modular packages.** A split into config/engine/ledger services would add three databases and three contracts for a demo whose value is numerical fidelity. Decision: one service, package boundaries mirroring the future split (pricing, tier, daycount, ledger, adjust), documented as seams.

2. **BigDecimal everywhere, no `double` in the domain.** `Precision` centralises `trunc14`, `trunc5`, `round2` using `RoundingMode.DOWN` (toward zero, which is what "truncated" means for negative NCI) and `HALF_UP` for presentment. Alternative rejected: `double` (non-deterministic, violates FR-07) and JSR-354 `Monetary` (adds a dependency without changing arithmetic).

3. **Method A uses an analytic rational path.** Reproducing TC-012's 500.00000 is impossible with `trunc14(0.06/360)` (gives 499.99999). Per decision D01 the contractual 30/360 result wins: Method A divides `balance × rate × days / 360` at high precision. The reported `dailyFactor` stays `trunc14(rate/360)` for transparency. Methods B/C/E keep the strict truncated-factor path, which reproduces every other case exactly.

4. **Rates stored as decimal fractions.** 7% is persisted as `0.07000000`, avoiding a percent/decimal conversion trap at every boundary; the UI renders percentages.

5. **Closed cent tier intervals with deployment validation.** Tier cells are `[lower, upper]` with `upper = nextLower − 0.01`. Validation runs at seed/import time and rejects gaps, overlaps and `floor > cap`, matching the FRD's "fail during deployment" rule.

6. **Idempotency by deterministic key.** Adjustment keys derive from account + value date + delta + reason; posting keys from account + period + type. A unique constraint plus a lookup makes replays return the existing record with a `DUPLICATE_SUPPRESSED` flag rather than throwing.

7. **Fixtures as a server-side registry.** `GoldenFixtures` defines all 26 scenarios (inputs plus expected stored/display/factor/type). Tests compare against it; the UI and E2E fetch it from `/api/v1/scenarios`. Alternative rejected: duplicating scenario data in JS and JUnit (drift risk).

8. **H2 in file mode for the console, in-memory for tests.** Explicit `NUMERIC(18,14)`/`NUMERIC(18,5)`/`NUMERIC(18,2)` columns, because H2 enforces declared scale and silent rounding must be caught.

## Risks / Trade-offs

- **JDK 26 is the only installed JDK** → compile with `--release 21`; if Spring fails to start, install `openjdk@21`.
- **Spec arithmetic inconsistencies (TC-003 intermediate CF, TC-012 truncation)** → assert the documented final oracles, record derivations and deviations in `docs/spec/decisions.md`, never silently "fix" the specification.
- **Six of the 26 cases have no numeric oracle** (007, 018, 019, 021, 023, 025) → assert rule-level outcomes (applied rate, exemption, zero accrual, duplicate count, exception code, audit level).
- **H2 is not the production store** → the schema mirrors the FRD's relational contract so a later Oracle/DB2 port is a dialect change, not a redesign.
- **Performance NFR (10M accounts / 2h)** is not measurable at this scale → documented as an explicit limitation.

## Migration Plan

Greenfield. Deployment order: start the service (seeds idempotently), start the console, run E2E. Rollback is removing the deployable; no shared state is mutated outside its own H2 file.

## Open Questions

None that affect the specification, approach or task breakdown.
