# Requirements traceability matrix

Bi-directional map: specification source → functional requirement → golden case → automated test → UI surface.

## Functional requirements

| FR | Requirement | Test cases | Automated tests | UI surface |
|---|---|---|---|---|
| FR-01 | Scheme & eligibility resolution | TC-007, TC-008, TC-011 | `GoldenScenarioTest`, `InterestApiIntegrationTest` | Calculation Studio → resolution chain |
| FR-02 | 4-layer pricing & clamping | TC-006, TC-008, TC-009, TC-010, TC-026 | `RateCompositionServiceTest`, `GoldenScenarioTest` | Calculation Studio → pricing layers |
| FR-03 | 2D tiering | TC-004, TC-006, TC-008 | `TierMatrixTest`, `GoldenScenarioTest` | Configuration → tier matrix |
| FR-04 | Straight vs multi-step | TC-001, TC-002, TC-010 | `TierMatrixTest`, `GoldenScenarioTest` | Calculation Studio → tier slices |
| FR-05 | Simple & daily compound | TC-003 | `GoldenScenarioTest`, `PrecisionTest` | Calculation Studio → factor panel |
| FR-06 | Day-count & intervals | TC-012, TC-013, TC-014, TC-015, TC-016 | `DayCountConventionTest`, `GoldenScenarioTest` | Calculation Studio → interval segments |
| FR-07 | Precision & rounding | TC-001, TC-002, TC-012, TC-017 | `PrecisionTest`, `GoldenScenarioTest` | raw / stored / display triple |
| FR-08 | NCI & routing | TC-017, TC-018, TC-019, TC-020, TC-021 | `GoldenScenarioTest`, `InterestApiIntegrationTest` | Calculation Studio → interest type / fee |
| FR-09 | Backdated deltas | TC-022, TC-023 | `InterestApiIntegrationTest`, `GoldenScenarioTest` | Adjustments |
| FR-10 | Ledger, capitalization, reconciliation | TC-024 | `InterestApiIntegrationTest`, `GoldenScenarioTest` | Accrual Ledger, Postings |
| FR-11 | Audit & NFRs | TC-023, TC-024, TC-025 | `InterestApiIntegrationTest`, `GoldenScenarioTest` | Audit |

## Golden cases

| TC | Category | Rule under test | Expected stored | Expected display | UI page |
|---|---|---|---|---|---|
| TC-001 | A | Straight + simple, /365, 2 days | 172.60273 | 172.60 | calculate |
| TC-002 | A | Multi-step simple, 3 slices | 134.24657 | 134.25 | calculate |
| TC-003 | A | Multi-step compound + opening accrual | 134.64064 | 134.64 | calculate |
| TC-004 | A | Tier boundary inclusivity (2 sub-cases) | 10.95890 / 13.69863 | 10.96 / 13.70 | calculate |
| TC-005 | A | Zero balance | 0.00000 | 0.00 | calculate |
| TC-006 | B | 2D quadrants Q1–Q4 | 0 / 0.34722 / 0.00111 / 0.36111 | 0.00 / 0.35 / 0.00 / 0.36 | calculate |
| TC-007 | B | Staff preferential spread | rate 1.00100% / 0.00100% | — | calculate |
| TC-008 | B | AUD 4-tier + tier-2 source override | 0.09444 | 0.09 | calculate |
| TC-009 | B | 4-layer floor clamp | 0.00277 | 0.00 | calculate |
| TC-010 | B | Corporate derived floor | 0.97222 | 0.97 | calculate |
| TC-011 | B | Override expiry | 16.43835 / 10.95890 | — | calculate |
| TC-012 | C | Method A 30/360 | 500.00000 | 500.00 | calculate |
| TC-013 | C | Method C leap vs non-leap | 13.66120 / 13.69863 | — | calculate |
| TC-014 | C | Method E fixed 365 | 12.32876 | 12.33 | calculate |
| TC-015 | C | Weekend 3-day accrual | 41.09589 | 41.10 | calculate |
| TC-016 | C | Mid-weekend split | 38.35616 | 38.36 | calculate |
| TC-017 | D | Standard NCI | −1.36986 | fee 1.37 | calculate |
| TC-018 | D | Floor prevents NCI | 0.00000 | 0.00 | calculate |
| TC-019 | D | Exemption flag | 0.00000 | 0.00 | calculate |
| TC-020 | D | Sign transition, non-netting | −1.36986 + debit 4.38356 | 1.37 / 4.38 | calculate |
| TC-021 | D | Unauthorised overdraft | 0.00000 | exception | calculate |
| TC-022 | E | Backdated delta | +20.54794 | 20.55 | adjustments |
| TC-023 | E | Idempotent replay | +20.54794, 0 duplicates | suppressed | adjustments |
| TC-024 | E | Roll-forward + capitalisation | closing 0.00000 | BALANCED | ledger |
| TC-025 | E | Missing fixing fallback | rate 0.00100% | WARNING | calculate |
| TC-026 | E | Cap clamp | 16.43835 | 16.44 | calculate |

## Source references

| Source | Reference | Covered by |
|---|---|---|
| FRD §3.1–3.11 | FR-01…FR-11 | all rows above |
| FRD §4.1 | relational schema | `docs/spec/domain-model.md` |
| FRD §4.2 | JSON contract | `openapi.yaml` CalculationRequest/Response |
| FRD §5 | 26 golden cases | golden suites |
| FRD §7 | D01–D15 | `decisions.md` |
| Deck slides 1–7 | pipeline, pricing, precision, controls | requirements G-01…G-06, FR-02/05/07/09/10 |
