# interest-operations-console Specification

## Purpose
The HSBC-branded web console through which operations staff simulate credit-interest calculations, inspect full pricing and tiering breakdowns, review accrual and posting positions, submit backdated adjustments, run capitalization, and confirm configuration and reconciliation health.

## Requirements

### Requirement: Golden scenario presets

The console SHALL offer the 26 specification scenarios as loadable presets so that a reviewer can reproduce any documented case without manual data entry, and the preset list SHALL be served by the engine rather than hard-coded in the browser.

#### Scenario: Load and run a preset
- **WHEN** the operator selects preset `TC-001` and runs the calculation
- **THEN** the form is populated from the engine, the result shows stored 172.60273 and display 172.60, and the verdict is PASS

### Requirement: Calculation breakdown transparency

The console SHALL display the full audit trail of a calculation: scheme resolution chain with the winning rule, the four pricing layers with intermediate values, the located tier or every tier slice, the factor derivation with denominator, the interval segments when split, and the raw, stored and display amounts side by side.

#### Scenario: Breakdown exposes pricing layers
- **WHEN** the operator runs TC-009
- **THEN** the console shows source 0.08190%, base 0.07371%, derived -0.09629%, clamped 0.00100% and stored 0.00277

#### Scenario: Breakdown exposes interval splitting
- **WHEN** the operator runs TC-016
- **THEN** the console shows two sub-intervals, 1 day at 4.00000% and 2 days at 5.00000%, totalling 38.35616

### Requirement: Accrual ledger and reconciliation view

The console SHALL show accruals for an account in date order with running position, and SHALL display the roll-forward proof with its residual and status.

#### Scenario: Capitalize from the ledger
- **WHEN** the operator capitalizes the current period for an account
- **THEN** a posting instruction appears in the postings view and the accrual position is shown as 0.00000 with status `BALANCED`

### Requirement: Adjustment workflow

The console SHALL capture a value date, delta balance, reason code and idempotency key, submit the backdated adjustment, and make a suppressed duplicate visually explicit.

#### Scenario: Duplicate adjustment is visibly suppressed
- **WHEN** the operator submits the same adjustment twice with one idempotency key
- **THEN** the second attempt displays "duplicate suppressed" and the journal shows exactly one record

### Requirement: Configuration validation surface

The console SHALL list schemes, their tier matrix and market fixings, and SHALL surface deployment validation failures with their error codes.

#### Scenario: Invalid configuration is visible
- **WHEN** a scheme contains a tier gap or floor above cap
- **THEN** the configuration page marks the scheme invalid and shows `TIER_GAP` or `FLOOR_GT_CAP`

### Requirement: Operational dashboard

The console SHALL show portfolio KPIs — accounts processed, total credit accrued, total NCI charged, postings issued, reconciliation exceptions — plus a recent-accrual trend and the latest audit activity.

#### Scenario: Dashboard reflects processed accruals
- **WHEN** at least one end-of-day run has been processed
- **THEN** the dashboard shows a non-zero processed-account count and the accrued total matches the ledger
