Feature: Accrual ledger lifecycle and reconciliation
  Every stored position must be provable and never silently adjusted.

  Background:
    Given the engine persists accruals at 5 decimals with a 14-decimal factor

  Scenario: Daily accrual persists the truncated stored amount
    When an end-of-day run calculates HKD 172.602739719
    Then the persisted accrued amount is 172.60273

  Scenario: Consecutive runs carry the opening position forward
    Given day 1 closes with an accrual position
    When day 2 is processed
    Then day 2's opening position equals day 1's closing position

  Scenario: Capitalization is idempotent
    Given a period has already been capitalized for an account
    When the same capitalization is requested again
    Then the existing instruction is returned
    And no additional posting instruction is created

  Scenario: Reconciliation alarm on residual
    Given the roll-forward residual exceeds 0.00001
    When the reconciliation record is written
    Then the status is ALARM
    And an audit event is raised

  Scenario: Adjustment is audited
    When an operator submits a backdated adjustment as ops.user
    Then an audit event records the operator, account, delta and idempotency key
