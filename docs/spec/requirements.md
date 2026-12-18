# OBS Credit Interest — Requirements (SDD source of truth)

Derived from `OBS_Credit_Interest_Functional_Spec_and_Test_Cases.docx` (OBS-ENG-FRD-TEST-2026-V1.0) and the functional architecture deck. This file is normative: the API contract (`openapi.yaml`), the golden fixtures and every test must trace back to a requirement below.

## Global principles

| Rule | Statement |
|---|---|
| G-01 | Calculation is deterministic: identical inputs, pricing, calendar and dates produce identical outputs on any platform. |
| G-02 | All money and rate arithmetic uses arbitrary-precision decimal; binary floating point is prohibited. |
| G-03 | NCI is never netted against credit interest or overdraft interest. |
| G-04 | History is immutable; retroactive change produces additive deltas only. |
| G-05 | Every calculation run, adjustment and posting carries a deterministic idempotency key. |
| G-06 | Rates are stored and transported as decimal fractions (`7% = 0.07`); the UI renders percentages. |

## FR-01 — Account eligibility and scheme resolution

**Requirement.** Resolve exactly one scheme per account per processing date using precedence: (1) active account scheme override, (2) account tier override, (3) customer segment scheme, (4) product default scheme. Overrides apply while `ValidFrom <= date <= ValidTo` and revert automatically on `ValidTo + 1`. Staff salary plans are isolated from relationship bonuses.

**Determinants.** Currency, product code, customer group, staff indicator, TRB, override registry.

**Acceptance.** TC-007 (staff plan), TC-011 (override expiry 31 Dec 2026 → 1 Jan 2027). Resolution must return the winning rule and the full chain.

## FR-02 — Multi-layer pricing and rate composition

**Requirement.** Compose the applied rate in this fixed order:

```
R_source  = fixing rate (or absolute fixed rate)
R_base    = R_source × (1 + marginPct) + marginAdditive
R_tier    = R_base  × (1 + variancePct) + tierSpread + bonusSpread
R_final   = min(max(R_tier, minRateFloor), maxRateCap)
```

Permitted ranges: multiplier −100%…+500%, additive ±10.00%, variance −100%…+100%, spread ±10.00%, `minRate <= maxRate`.

**Acceptance.** TC-006 (2D bonus), TC-008 (tier override source substitution), TC-009 (floor clamp), TC-010 (derived floor), TC-026 (cap clamp). Inverted bounds rejected with `FLOOR_GT_CAP`.

## FR-03 — Two-dimensional tiering

**Requirement.** Up to 10 TRB bands × 10 balance bands. Boundary rules: closed cent intervals `[lower, upper]`, `upper = nextLower − 0.01`, top band open-ended. Gaps and overlaps are prohibited and must fail validation (`TIER_GAP`).

**Acceptance.** TC-004 (boundary inclusivity at 99,999.99 / 100,000.00), TC-006 (quadrant matrix), TC-008 (four AUD bands).

## FR-04 — Tier calculation methods

**Requirement.** Straight = locate one tier and apply its rate to 100% of the balance. Multi-step = slice the balance through consecutive bands and price each slice at its own rate, `Slice_i = min(balance, upper_i) − lower_i` floored at 0.

**Acceptance.** TC-001 (straight), TC-002 (multi-step), TC-010 (straight corporate).

## FR-05 — Simple and daily compound interest

**Requirement.** Simple: `balance × N × factor`. Daily compound: `Σ basisSlice_k × trunc14((1 + f_k)^N − 1)`. For multi-step compounding, opening accrued interest is added to the basis and allocated to the highest active slice.

**Acceptance.** TC-003 (multi-step compound with opening accrual), TC-001/TC-002 (simple).

## FR-06 — Day-count conventions and interval processing

**Requirement.** Options: A = 30/360, B = Actual/360, C = Actual/365 or 366 (leap), E = Actual/365 fixed. Accrue all calendar days from the processing date to `nextProcessingDate − 1`. Split the interval when a rate, balance, override or eligibility changes mid-interval.

**Acceptance.** TC-012 (Method A), TC-013 (Method C leap), TC-014 (Method E), TC-015 (weekend), TC-016 (mid-weekend split).

## FR-07 — Precision and rounding

| Stage | Scale | Rule |
|---|---|---|
| Daily rate factor | 14 | truncate toward zero of `rate / denominator` |
| Compound factor | 14 | truncate toward zero of `(1+f)^N − 1` |
| Stored daily accrual | 5 | truncate toward zero |
| Display / payout | 2 | half-up |
| NCI customer charge | 2 | half-up of absolute value |

Exception mandated by decision D01: Method A full-month 30/360 is computed analytically so that a 30-day month yields exactly 500.00000.

**Acceptance.** TC-001, TC-002, TC-012, TC-017 (negative truncation).

## FR-08 — Negative credit interest and routing

**Requirement.** NCI applies when `balance > 0` and `appliedRate < 0`. Signed accrual is stored negative; the customer charge is the positive 2dp fee classified `NCI_CHARGE`. Exemption flag clamps rate to 0. A floor of 0 prevents NCI. A negative balance stops NCI immediately and routes to the overdraft path without credit accrual.

**Acceptance.** TC-017 (standard NCI), TC-018 (floor), TC-019 (exemption), TC-020 (sign transition, non-netting), TC-021 (unauthorised overdraft).

## FR-09 — Backdated recalculation and delta adjustments

**Requirement.** Replay each affected day from the value date to `currentDate − 1`, recompute, and post `DeltaAccrual = Σ(revised − original)` as an immutable adjustment on the current date, protected by a unique idempotency key. Replays post zero duplicates.

**Acceptance.** TC-022 (+20.54794), TC-023 (zero duplicates).

## FR-10 — Accrual ledger, capitalization and reconciliation

**Requirement.** Daily roll-forward `Opening(d) = Closing(d−1)`; at capitalization sum accruals and adjustments, emit one idempotent posting instruction and reset the position; prove `Opening + ΣAccruals + ΣAdjustments − Capitalized = Closing` within 0.00001, else alarm.

**Acceptance.** TC-024 (proof balances at 0.00000).

## FR-11 — Security, audit and non-functional controls

**Requirement.** Every configuration change, run, adjustment and posting records timestamp, operator, action, entity and before/after values. Performance targets from the FRD (10M accounts / 2h, p99 50 ms) are architectural goals, not verifiable in this environment.

**Acceptance.** Audit event assertions in the ledger integration suite; performance limitation documented in README.

## Controlled exceptions

| Code | Trigger | Expected behaviour |
|---|---|---|
| `MISSING_FIXING` | required fixing absent and no fallback | HTTP 422, no accrual |
| `PRIOR_FIXING_APPLIED` (warning) | fallback used | proceed, audit level WARNING |
| `TIER_GAP` / `TIER_OVERLAP` | invalid matrix | reject scheme at deployment |
| `FLOOR_GT_CAP` | floor above cap | reject scheme |
| `UNAUTHORIZED_OVERDRAFT_DETECTED` | negative balance without OD | zero accrual, routed |
| `DUPLICATE_SUPPRESSED` | repeated idempotency key | return existing record, no posting |
