# credit-interest-calculation Specification

## Purpose
Deterministic calculation of credit interest for positive deposit balances, covering pricing composition, tiering, day-count conventions, compounding, precision and negative credit interest so that identical inputs always produce byte-identical financial outputs.

## Requirements

### Requirement: Scheme and eligibility resolution

The engine SHALL resolve exactly one active interest scheme per account and processing date using the precedence: account scheme override, account tier override, customer segment scheme, product default scheme. An account override SHALL apply only while `ValidFrom <= processingDate <= ValidTo` and SHALL revert automatically on `ValidTo + 1`.

#### Scenario: Promotional override expires automatically
- **WHEN** account `ACC-OVR` has override scheme `CIRCCCL07` valid to 2026-12-31 and is processed on 2026-12-31
- **THEN** the resolved scheme is `CIRCCCL07` and the applied rate is 6.00000%
- **AND WHEN** the same account is processed on 2027-01-01
- **THEN** the resolved scheme is the product default `CIRCCCL00` and the applied rate is 4.00000%

#### Scenario: Staff salary plan is isolated from relationship bonus
- **WHEN** an account has staff indicator `Y` and a balance of HKD 500,000.00
- **THEN** the staff plan applies a +1.00000% spread giving 1.00100% and no customer relationship bonus is stacked

### Requirement: Four-layer rate composition with clamping

The engine SHALL compose the applied rate in a fixed order: source fixing, bank base margin, tier variance/spread, then floor/cap clamp. It SHALL reject a configuration whose minimum floor exceeds its maximum cap.

#### Scenario: Negative derived rate is floored
- **WHEN** USDTD2 is 0.08190%, the base margin multiplier is 90%, the tier spread is -0.17000%, and the floor is 0.00100%
- **THEN** the derived rate is -0.09629% and the applied rate is clamped to 0.00100%

#### Scenario: Cap clamps a combined spread
- **WHEN** the base rate is 4.75000%, the tier spread is +1.50000% and the cap is 6.00000%
- **THEN** the applied rate is 6.00000% and the one-day accrual on HKD 100,000.00 is 16.43835

#### Scenario: Inverted bounds are rejected
- **WHEN** a scheme is configured with a floor of 2.00% and a cap of 1.00%
- **THEN** scheme validation fails with code `FLOOR_GT_CAP` and the scheme cannot be deployed

### Requirement: Two-dimensional tier selection

The engine SHALL select a tier cell by Total Relationship Balance band and account day-end balance band, using closed cent intervals `[lower, upper]` where `upper = nextLower - 0.01`. Gaps and overlaps SHALL fail scheme validation.

#### Scenario: Four-quadrant pricing resolves correctly
- **WHEN** an account has TRB >= CNY 1,000,000, balance >= CNY 5,000.00, base rate 0.25% and a +0.01% relationship bonus
- **THEN** the applied rate is 0.26000% and the one-day accrual on CNY 50,000.00 is 0.36111

#### Scenario: Boundary inclusivity
- **WHEN** the balance is exactly HKD 99,999.99 the Tier 1 rate 4.00000% applies
- **AND WHEN** the balance is exactly HKD 100,000.00 the Tier 2 rate 5.00000% applies

#### Scenario: Tier gap is rejected at deployment
- **WHEN** Tier 1 ends at 4,999.99 and Tier 2 starts at 5,001.00
- **THEN** validation fails with code `TIER_GAP`

### Requirement: Tier calculation methods

The engine SHALL support straight tiering, pricing 100% of the balance at the located tier rate, and multi-step tiering, slicing the balance through consecutive bands and pricing each slice at its own rate.

#### Scenario: Straight tiering
- **WHEN** HKD 450,000.00 is processed for 2 days at the located Tier 3 rate of 7.00000% under /365
- **THEN** the stored accrual is 172.60273 and the display amount is 172.60

#### Scenario: Multi-step tiering sums slices
- **WHEN** HKD 450,000.00 is sliced across 4%, 5% and 7% bands for 2 days under /365
- **THEN** the stored accrual is 134.24657 and the display amount is 134.25

### Requirement: Simple and daily compound interest

The engine SHALL support simple interest `balance × days × factor` and daily compound interest `trunc14((1+factor)^days − 1)`. For multi-step compounding the opening accrued interest SHALL be added to the calculation basis and allocated to the highest active tier slice.

#### Scenario: Multi-step compounding with opening accrual
- **WHEN** the ledger balance is HKD 450,000.00, opening accrued interest is HKD 1,000.00 and the scheme compounds for 2 days
- **THEN** the compounding basis is HKD 451,000.00 with the opening accrual in the top slice, and the stored accrual is 134.64064

### Requirement: Day-count conventions and interval accrual

The engine SHALL derive the day-count denominator per convention: A = 30/360, B = Actual/360, C = Actual/365 or 366 by leap year, E = Actual/365 fixed. It SHALL accrue every calendar day from the processing date up to but excluding the next processing date, and SHALL split the interval whenever a rate or balance changes mid-interval.

#### Scenario: Method A full month is analytically exact
- **WHEN** HKD 100,000.00 accrues for 30 days at 6.00000% under Method A
- **THEN** the stored accrual is 500.00000

#### Scenario: Leap year denominator under Method C
- **WHEN** HKD 100,000.00 at 5.00000% accrues for one day on 2024-07-15
- **THEN** the denominator is 366 and the stored accrual is 13.66120

#### Scenario: Weekend interval splits on a rate change
- **WHEN** Friday to Monday is processed with 4.00000% on Friday and 5.00000% on Saturday and Sunday
- **THEN** the interval is split into 1 day at 4.00000% and 2 days at 5.00000%, giving a stored accrual of 38.35616

### Requirement: Precision and rounding contract

The engine SHALL use arbitrary-precision decimal arithmetic throughout, SHALL truncate the daily rate factor and compound factor to 14 decimals toward zero, SHALL truncate the stored daily accrual to 5 decimals toward zero, and SHALL present payout amounts at 2 decimals with half-up rounding. Binary floating point SHALL NOT be used for money.

#### Scenario: Truncation is toward zero for a negative accrual
- **WHEN** a signed NCI accrual of -1.369863013... is stored
- **THEN** the stored value is -1.36986 and the customer fee is 1.37

### Requirement: Negative credit interest and balance routing

The engine SHALL apply NCI only when the day-end balance is positive and the applied rate is negative, SHALL record it as `NCI_CHARGE` never netted against credit or overdraft interest, SHALL clamp to zero when the account has an NCI exemption flag, and SHALL route a negative balance out of the credit engine without producing accrual.

#### Scenario: Standard NCI charge
- **WHEN** EUR 100,000.00 is processed for one day at -0.50000% under /365 with no exemption and no floor
- **THEN** the stored accrual is -1.36986 and the customer fee is 1.37

#### Scenario: Exemption flag suppresses NCI
- **WHEN** an account with NCI exemption `Y` resolves to -0.50000%
- **THEN** the applied rate is 0.00000% and the accrued amount is 0.00000

#### Scenario: Negative balance is routed out of the credit engine
- **WHEN** the day-end balance is HKD -20,000.00
- **THEN** the credit accrual is 0.00000 and the result carries exception `UNAUTHORIZED_OVERDRAFT_DETECTED`

### Requirement: Controlled pricing exceptions

The engine SHALL use an explicitly configured fallback fixing when the primary market fixing is missing, and SHALL raise a controlled exception when no fallback exists. It SHALL NOT invent a rate or guess a missing calendar.

#### Scenario: Missing fixing uses configured fallback
- **WHEN** USDTD2 has no fixing on the value date and the scheme configures a prior-business-day fallback USDTDR = 0.00100%
- **THEN** the applied rate is 0.00100% and the result carries audit level `WARNING` with reason `PRIOR_FIXING_APPLIED`
