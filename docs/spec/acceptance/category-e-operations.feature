Feature: Backdated recalculations, capitalization and operational controls

  Scenario: TC-022 backdated deposit delta
    Given an account accruing at 5.00000% under day option C
    And a deposit of HKD 50,000.00 is backdated by 3 days
    When the engine replays the affected days
    Then the daily factor is 0.00013698630136
    And the delta adjustment is +20.54794 posted on the current date
    And the original daily accrual rows are unchanged

  Scenario: TC-023 replay protection
    Given the TC-022 adjustment has been posted with its idempotency key
    When the identical request is replayed
    Then the engine detects the duplicate key
    And zero additional adjustments are posted
    And the response reports the duplicate as suppressed

  Scenario: TC-024 month-end capitalization and roll-forward proof
    Given an opening accrual of HKD 1,000.00
    And HKD 100.00 of daily accruals in the period
    And HKD 20.00 of adjustments
    When the period is capitalized
    Then a single posting instruction for HKD 1,120.00 is generated
    And the closing accrual is 0.00000
    And the reconciliation residual is 0.00000 with status BALANCED

  Scenario: TC-025 missing market fixing with fallback
    Given the USDTD2 fixing is missing on the value date
    And the scheme configures a prior-business-day fallback USDTDR 0.00100%
    When the account is processed
    Then the fallback rate is applied
    And the result carries audit level WARNING with reason PRIOR_FIXING_APPLIED
    But if no fallback is configured then the engine raises MISSING_FIXING and posts no accrual

  Scenario: TC-026 maximum rate cap enforcement
    Given a base rate of 4.75000% and a tier spread of +1.50000%
    And a maximum rate cap of 6.00000%
    When HKD 100,000.00 is processed for 1 day
    Then the applied rate is 6.00000% and the stored accrual is 16.43835
