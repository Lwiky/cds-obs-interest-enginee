Feature: Core tiering and calculation modes
  As an operations analyst I want the engine to reproduce the documented
  straight and multi-step accruals so that payouts are auditable.

  Background:
    Given rates are held as decimal fractions
    And all intermediate factors are truncated to 14 decimals toward zero

  Scenario: TC-001 straight tiering with simple interest
    Given account ACC-001 with HKD 450,000.00, TRB HKD 450,000.00 and opening accrual HKD 1,000.00
    And tiers 0-99,999.99 at 4%, 100,000-299,999.99 at 5%, 300,000-499,999.99 at 7%, 500,000+ at 9%
    And the scheme uses straight tiering, simple interest and day option C
    When the engine processes 2001-02-03 with next processing date 2001-02-05
    Then the located tier is Tier 3 at 7.00000%
    And the daily factor is 0.00019178082191
    And the stored accrual is 172.60273
    And the display amount is 172.60

  Scenario: TC-002 multi-step tiering slices the balance
    Given account ACC-002 with HKD 450,000.00 under a multi-step simple scheme on day option C
    And three balance bands at 4%, 5% and 7%
    When the engine accrues 2 calendar days
    Then slices of 100,000.00, 200,000.00 and 150,000.00 are priced at their own rates
    And the stored accrual is 134.24657
    And the display amount is 134.25

  Scenario: TC-003 multi-step daily compounding includes opening accrual
    Given a ledger balance of HKD 450,000.00 and opening accrued interest of HKD 1,000.00
    And the scheme uses multi-step daily compounding on day option C
    When the engine accrues 2 calendar days
    Then the compounding basis is HKD 451,000.00
    And the opening accrual is allocated to the highest active slice
    And the stored accrual is 134.64064
    And the display amount is 134.64

  Scenario Outline: TC-004 tier boundary inclusivity
    Given a straight Tier 1 band 0-99,999.99 at 4% and Tier 2 band 100,000-299,999.99 at 5%
    When the engine accrues 1 day on a balance of <balance>
    Then the located tier is <tier> and the stored accrual is <stored>

    Examples:
      | balance   | tier   | stored   |
      | 99999.99  | Tier 1 | 10.95890 |
      | 100000.00 | Tier 2 | 13.69863 |

  Scenario: TC-005 zero balance accrues zero
    Given a ledger balance of HKD 0.00 on a 4.00000% scheme
    When the engine accrues 1 day
    Then the stored accrual is 0.00000 and the display amount is 0.00
