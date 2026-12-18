Feature: Two-dimensional pricing and overrides
  Multi-layer rate composition across relationship and balance bands.

  Scenario: TC-006 four-quadrant ESSA pricing
    Given a CNY scheme with base rate CNYTDR 0.25% and day option B
    And TRB bands below and above CNY 1,000,000.00
    And balance bands below and above CNY 5,000.00
    When an account with TRB >= 1,000,000.00 and balance 50,000.00 is processed for 1 day
    Then the tier applies zero variance plus a 0.01% relationship bonus
    And the applied rate is 0.26000%
    And the stored accrual is 0.36111

  Scenario Outline: TC-006 quadrants
    Given the ESSA CNY scheme
    When the account has TRB <trb> and balance <balance>
    Then the applied rate is <rate> and the stored accrual is <stored>

    Examples:
      | trb       | balance | rate     | stored  |
      | 500000.00 | 4000.00 | 0.000000 | 0.00000 |
      | 500000.00 | 50000.00| 0.002500 | 0.34722 |
      | 2000000.0 | 4000.00 | 0.000100 | 0.00111 |
      | 2000000.0 | 50000.00| 0.002600 | 0.36111 |

  Scenario: TC-007 staff salary preferential plan
    Given a staff salary account with indicator Y and base rate BRHKD0 0.00100%
    When the balance is HKD 500,000.00
    Then the staff spread of +1.00000% applies and the applied rate is 1.00100%
    When the balance is HKD 6,000,000.00
    Then no staff spread applies and the applied rate is 0.00100%
    And no relationship bonus is stacked

  Scenario: TC-008 AUD tiers with a tier-2 source-rate override
    Given an AUD MSA scheme with base ONAUBD 2.57500% and four bands
    And an account tier override on Tier 2 substituting AUDTD2 2.50340%
    When the balance is 750,000.00
    Then the override rate 0.00340% is applied instead of the standard 0.07500%

  Scenario: TC-009 four-layer composition clamped by the floor
    Given USDTD2 fixing 0.08190% and a 90% margin multiplier
    And a tier spread of -0.17000%, floor USDTDR 0.00100% and cap 0.10000%
    When a USD 100,000.00 balance is processed for 1 day under day option B
    Then the base rate is 0.07371% and the derived rate is -0.09629%
    And the applied rate is clamped to 0.00100%
    And the stored accrual is 0.00277

  Scenario: TC-010 corporate derived floor
    Given a USD corporate scheme with bands 0-20M, 20M-50M and 50M+
    When a USD 35,000,000.00 balance is processed
    Then Tier 2 derives -0.05629% and is floored to 0.00100%
    And the stored accrual is 0.97222

  Scenario: TC-011 account override expiry
    Given account ACC-OVR with override CIRCCCL07 at 6.00000% valid to 2026-12-31
    When processed on 2026-12-31
    Then the applied rate is 6.00000% and the stored accrual is 16.43835
    When processed on 2027-01-01
    Then the default scheme CIRCCCL00 applies at 4.00000% and the accrual is 10.95890
