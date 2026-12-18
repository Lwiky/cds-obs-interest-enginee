Feature: Operations console
  The web console must make the engine's decisions inspectable and actionable.

  Scenario: Load a golden preset and run it
    Given the operator opens the Calculation Studio
    When the operator selects preset TC-001
    Then the form is populated from the engine's scenario registry
    And running the calculation displays stored 172.60273, display 172.60 and verdict PASS

  Scenario: Breakdown shows pricing and tiering
    Given the operator runs TC-009
    Then the console displays source 0.08190%, base 0.07371%, derived -0.09629% and applied 0.00100%
    And it displays stored 0.00277

  Scenario: Breakdown shows interval splitting
    Given the operator runs TC-016
    Then the console lists sub-interval 1 day at 4.00000% and 2 days at 5.00000%
    And it displays total 38.35616

  Scenario: Duplicate adjustment is visibly suppressed
    Given the operator submits an adjustment with idempotency key K
    When the operator submits the same adjustment again
    Then the console displays "duplicate suppressed"
    And the journal shows exactly one record

  Scenario: Configuration validation is surfaced
    Given a scheme contains a tier gap or a floor above its cap
    Then the configuration page marks the scheme invalid
    And shows error code TIER_GAP or FLOOR_GT_CAP

  Scenario: Dashboard reflects processed accruals
    Given at least one end-of-day run has been processed
    Then the dashboard shows a non-zero processed account count
    And the accrued total matches the ledger
