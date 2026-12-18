# Domain model

## Processing pipeline (7 stages)

| Stage | Name | Responsibility |
|---|---|---|
| 1 | Validation & ingestion | Validate account status, currency, positive balance; accept balance, TRB, current and next processing date. |
| 2 | Scheme & eligibility | Resolve scheme via the FR-01 precedence chain and record the winning rule. |
| 3 | Pricing & clamping | Compose the 4 layers, locate the 2D tier cell, clamp to floor/cap. |
| 4 | Day-count & factor | Determine option, denominator and 14-dp daily factor. |
| 5 | Tier slicing & accrual | Straight or multi-step, simple or compound. |
| 6 | Interval processing | Multi-day accrual and mid-interval splitting. |
| 7 | Adjustments, capitalization, reconciliation | Backdated deltas, period payout, roll-forward proof. |

## Entities

| Entity | Cardinality | Purpose |
|---|---|---|
| Account Interest Profile | 1 / account | Currency, product, customer group, staff flag, NCI exemption, override ids and validity. |
| Interest Scheme Definition | 1..n / product | Calculation mode, tier method, day option, base rate code, effective window, floor/cap. |
| Two-Dimensional Tier Matrix | 1..100 cells / scheme | TRB band × balance band, spreads, variance, bonus, floor/cap, source-rate substitution. |
| Market Reference Rate | 1 / code / date | Benchmark fixing with fallback code. |
| Daily Accrual Position | 1 / account / date / type | Balance, applied rate, 14-dp factor, 5-dp accrual, classification, status. |
| Adjustment Journal Record | 0..n | Value date, posting date, original, revised, delta, idempotency key, reason. |
| Posting Instruction | 1 / period / type | Capitalisation or NCI charge, total, idempotency key, status. |
| Reconciliation Balance Record | 1 / account / EOD | Opening, accruals, adjustments, capitalised, closing, residual, status. |
| Audit Event | 0..n | Timestamp, operator, action, entity, before/after. |

## Value objects

- `Rate` — decimal fraction, scale 8.
- `Money` — `BigDecimal` scale 2 for presentment only; persisted accruals use scale 5.
- `TierBand` — `[lower, upper]` scale 2, closed.
- `DailyFactor` — scale 14.
- `Interval` — `[from, to)` calendar days.

## Precision contract

| Value | Scale | Rounding | Example |
|---|---|---|---|
| Daily factor | 14 | truncate toward zero | `0.00019178082191` |
| Compound factor | 14 | truncate toward zero | `0.00038359842370` |
| Stored accrual | 5 | truncate toward zero | `172.60273` (`−1.36986`) |
| Display / payout | 2 | half-up | `172.60`, `1.37` |

## Persistence mapping

| Table | Key | Notable columns |
|---|---|---|
| `ACCOUNT_INTEREST_PROFILE` | `ACCOUNT_ID` | `CURRENCY`, `PRODUCT_CODE`, `CUSTOMER_GROUP`, `STAFF_IND`, `NCI_EXEMPT_IND`, `SCHEME_OVERRIDE_ID`, `OVERRIDE_FROM_DATE`, `OVERRIDE_TO_DATE` |
| `INTEREST_SCHEME_DEF` | `SCHEME_ID`, `VERSION_NO` | `CALC_MODE`, `TIER_METHOD`, `DAY_OPTION`, `BASE_RATE_CODE`, `MIN_RATE`, `MAX_RATE`, validity |
| `INTEREST_TIER_MATRIX` | `TIER_ID` | `TRB_LOWER/UPPER`, `BAL_LOWER/UPPER`, `BASE_SPREAD`, `PCT_VARIANCE`, `BONUS_SPREAD`, `MIN_RATE`, `MAX_RATE` |
| `MARKET_RATE_FIXING` | `RATE_CODE`, `FIXING_DATE` | `TENOR`, `BID_RATE`, `OFFER_RATE`, `APPLIED_RATE`, `STATUS`, `FALLBACK_RATE_CODE` |
| `DAILY_ACCRUAL_LEDGER` | `ACCRUAL_ID` | `ACCOUNT_ID`, `ACCRUAL_DATE`, `DAY_END_BALANCE`, `APPLIED_RATE`, `DAILY_FACTOR(18,14)`, `ACCRUED_AMOUNT(18,5)`, `INTEREST_TYPE`, `STATUS` |
| `INTEREST_ADJUSTMENT_LOG` | `ADJUSTMENT_ID` | `VALUE_DATE`, `POSTING_DATE`, `ORIGINAL_ACCRUAL`, `REVISED_ACCRUAL`, `DELTA_AMOUNT`, `IDEMPOTENCY_KEY UNIQUE` |
| `INTEREST_POSTING_INSTRUCTION` | `INSTRUCTION_ID` | `PERIOD_START/END`, `TOTAL_INTEREST`, `POSTING_TYPE`, `IDEMPOTENCY_KEY UNIQUE`, `STATUS` |
| `ACCRUAL_RECONCILIATION` | `RECON_ID` | `ACCOUNT_ID`, `BUSINESS_DATE`, components, `RESIDUAL`, `STATUS` |
| `AUDIT_EVENT` | `EVENT_ID` | `OCCURRED_AT`, `OPERATOR`, `ACTION`, `ENTITY_TYPE`, `ENTITY_ID`, `BEFORE_VALUE`, `AFTER_VALUE` |

## NCI and boundary rules

- `balance > 0` and `rate < 0` → signed accrual, `NCI_CHARGE` payout = half-up(abs).
- `balance == 0` → accrual exactly `0.00000`.
- `balance < 0` → no credit accrual; route with `UNAUTHORIZED_OVERDRAFT_DETECTED` (no overdraft facility) or `ROUTED_TO_DEBIT_ENGINE`.
- Exemption flag or 0% floor → applied rate 0, accrual 0.
