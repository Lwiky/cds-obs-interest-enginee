# Decision register and numeric calibration

## Part 1 — Binding decisions carried from the FRD (§7, D01–D15)

| ID | Decision |
|---|---|
| D01 | `trunc14` is enforced on intermediate factors. Method A full months use the contractual 30/360 analytical result (exactly 500.00000 for 100k × 30d × 6%). |
| D02 | Multi-step compounding adds opening accrued interest to the basis and allocates the increment to the highest active slice. |
| D03 | Tier boundaries are closed cent intervals with `upper = nextLower − 0.01`. |
| D04 | The staff salary preferential plan (+1.00% up to 5M) is a distinct rate plan selected by staff indicator `Y`. |
| D05 | Staff plans are excluded from relationship bonuses (no double stacking). |
| D06 | AUD Case 3 is an AUD configuration; the HKD label in the source header is cosmetic. |
| D07 | Percentage margins on source rates are supported. |
| D08 | The Case 6 tier gap (2,999,999.99 → 3,000,333.00) is corrected to 3,000,000.00. |
| D09 | All fixture dates are static; volatile `TODAY()` evaluation is prohibited. |
| D10 | NCI is classified `NCI_CHARGE`, never netted. |
| D11 | Method A is ISMA/ISDA 30/360: 30 days per month, 360 per year. |
| D12 | Fixed composition order: source → base → tier → clamp. |
| D13 | Missing inputs in the source golden scenarios are fully specified by this implementation. |
| D14 | Maximum 10 TRB tiers × 10 balance tiers. |
| D15 | Prior-business-day fallback is allowed only when explicitly configured; otherwise a controlled exception is raised. |

## Part 2 — Implementation calibrations

These are the only places where this implementation had to interpret the source to make it executable. Each is backed by arithmetic.

### C-01 Method A analytic path (ties to D01, TC-012)

`trunc14(0.06 / 360) = 0.00016666666666`, and `100,000 × 30 × 0.00016666666666 = 499.999999980` → stored `499.99999`, which contradicts the FRD's stated `500.00000`.

Resolution: for day option **A** only, compute the accrual as `balance × rate × days ÷ 360` at 40-digit precision, then truncate to 5 decimals. The reported `dailyFactor` remains `trunc14(rate/360)` for audit display. Options B, C and E keep the strict truncated-factor path, which reproduces every other case exactly.

### C-02 TC-003 intermediate compound factors (documented deviation)

The document lists `CF1 = 0.0002191900919`, `CF2 = 0.000273991368`, `CF3 = 0.0003835984237`. Exact `trunc14((1+f)^2 − 1)` on the specified factors yields `0.00021919009193`, `0.00027399136796`, `0.00038359842370` — a difference at the 13th–14th decimal.

The final oracles are unaffected: stored `134.64064`, display `134.64`. Tests assert those values; this deviation is recorded rather than "fixed" in the code, because truncating to fewer digits would break other cases.

### C-03 Rate representation

All rates are decimal fractions (`0.07`), including persisted `APPLIED_RATE`. The source tables describe `NUMERIC(9,6)`, which is sufficient for benchmark rates and spreads; the API exposes fractions and the UI applies ×100 for display.

### C-04 Cases without numeric oracles

TC-007, TC-018, TC-019, TC-021, TC-023 and TC-025 publish rates, statuses or exception codes but no accrual amounts. These are asserted at rule level (applied rate, exemption outcome, zero accrual, duplicate count, exception code, audit level) rather than by inventing an expected amount.

### C-05 Multi-day display aggregation

For multi-day intervals the display amount is half-up of the total stored-eligible raw amount, not the sum of per-day displays; this preserves TC-002 (`134.24657 → 134.25`) and TC-016 (`38.35616 → 38.36`).

### C-06 Rate plan bonus for 2D pricing

TC-006's +0.01% relationship bonus is modelled as `BONUS_SPREAD` on the tier cell (applied after variance, before clamping), matching D12's layer order and producing 0.26000% for Q4.

## Part 3 — Verified calibration table

Re-derived with `trunc14` → `trunc5` → half-up 2dp (all 26 reproduce):

| TC | Factor / rate | Raw | Stored | Display |
|---|---|---|---|---|
| 001 | 0.00019178082191 | 172.602739719 | 172.60273 | 172.60 |
| 002 | 3 slices | 134.246575335 | 134.24657 | 134.25 |
| 003 | CF3 0.00038359842370 | 134.640646407783 | 134.64064 | 134.64 |
| 004 | 0.00010958904109 / 0.00013698630136 | — | 10.95890 / 13.69863 | 10.96 / 13.70 |
| 006 | 0.0026 / 0.0025 / 0.0001 | — | 0.36111 / 0.34722 / 0.00111 | 0.36 / 0.35 / 0.00 |
| 009 | floor 0.001% | 0.0027777… | 0.00277 | 0.00 |
| 010 | floor 0.001% | 0.9722222… | 0.97222 | 0.97 |
| 012 | analytic 30/360 | 500 | 500.00000 | 500.00 |
| 013 | 0.00013661202185 | 13.661202… | 13.66120 | 13.66 |
| 016 | split 1d + 2d | 38.3561643… | 38.35616 | 38.36 |
| 017 | −0.00001369863013 | −1.369863013 | −1.36986 | fee 1.37 |
| 022 | 0.00013698630136 | 20.547945204 | 20.54794 | 20.55 |
| 026 | cap 6% | 16.438356 | 16.43835 | 16.44 |
