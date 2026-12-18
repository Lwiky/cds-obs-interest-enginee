# accrual-ledger-operations Specification

## Purpose
Persistence and lifecycle management of interest accrual positions so that every calculated amount is stored immutably, adjustments are replay-safe, capitalization produces a single idempotent posting instruction, and each end-of-day run can prove its roll-forward arithmetic.

## Requirements

### Requirement: Daily accrual ledger position

The engine SHALL persist one accrual row per account, per accrual date and per interest type, storing the day-end balance, applied rate, 14-decimal daily factor, 5-decimal accrued amount and interest classification. The opening position of day `d` SHALL equal the closing position of day `d-1`.

#### Scenario: Daily accrual is stored at five decimals
- **WHEN** an end-of-day run calculates HKD 172.602739719
- **THEN** the persisted `ACCRUED_AMOUNT` is 172.60273 and `DAILY_FACTOR` is 0.00019178082191

#### Scenario: Roll-forward carries the opening position
- **WHEN** consecutive end-of-day runs are processed for an account
- **THEN** each run's opening accrual equals the previous run's closing accrual

### Requirement: Backdated recalculation and delta adjustment

The engine SHALL replay every affected day from the value date to the day before the current processing date, recompute the accrual, and post the net difference `Σ(revised − original)` as a new immutable adjustment record on the current processing date. Original daily accruals SHALL NOT be modified.

#### Scenario: Backdated deposit produces a delta
- **WHEN** HKD 50,000.00 is backdated by 3 days at 5.00000% under /365
- **THEN** a single adjustment of +20.54794 is posted on the current processing date

#### Scenario: Replay is idempotent
- **WHEN** the identical recalculation request with the same idempotency key is submitted again
- **THEN** zero additional adjustments are posted and the response reports the duplicate as suppressed

### Requirement: Period capitalization and posting instructions

On the capitalization date the engine SHALL total accrued interest plus net adjustments, emit exactly one `CAPITALIZE` posting instruction with a unique idempotency key for the period, and reset the accrual position to zero. NCI payouts SHALL be emitted separately as `NCI_CHARGE` instructions.

#### Scenario: Month-end capitalization resets the position
- **WHEN** the position is HKD 1,000.00 opening + 100.00 accruals + 20.00 adjustments and the period is capitalized
- **THEN** one posting instruction for HKD 1,120.00 is created and the closing accrual is 0.00000

#### Scenario: Capitalization is not duplicated
- **WHEN** capitalization is requested twice for the same account and period
- **THEN** the second request returns the existing instruction and creates no new movement

### Requirement: Daily reconciliation proof

Every end-of-day run SHALL persist a reconciliation record proving `opening + daily accruals + adjustments − capitalized = closing` within a tolerance of 0.00001, and SHALL raise a reconciliation alarm when the residual exceeds that tolerance.

#### Scenario: Balanced reconciliation
- **WHEN** opening 1,000.00 + accruals 100.00 + adjustments 20.00 − capitalized 1,120.00 is evaluated
- **THEN** the residual is 0.00000 and the status is `BALANCED`

#### Scenario: Discrepancy raises an alarm
- **WHEN** the residual exceeds 0.00001
- **THEN** the reconciliation record status is `ALARM` and an audit event is raised

### Requirement: Audit trail

The engine SHALL record timestamp, operator, action, entity, and before/after values for every configuration change, calculation run, adjustment and capitalization.

#### Scenario: Adjustment is audited
- **WHEN** an operator submits a backdated adjustment with `X-Operator: ops.user`
- **THEN** an audit event records the operator, account, delta amount and idempotency key
