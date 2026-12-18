Feature: Negative credit interest and balance routing

  Scenario: TC-017 standard NCI on a positive deposit
    Given EUR 100,000.00 with a positive balance and an applied rate of -0.50000% under day option C
    And the account has no NCI exemption and no minimum floor
    When 1 day is accrued
    Then the daily factor is -0.00001369863013
    And the stored accrual is -1.36986
    And the customer fee is 1.37 classified as NCI_CHARGE

  Scenario: TC-018 minimum floor prevents NCI
    Given a derived rate of -0.30000% and a configured floor of 0.00000%
    When the account is processed
    Then the applied rate is 0.00000% and the NCI accrual is 0.00000

  Scenario: TC-019 exemption flag suppresses NCI
    Given an account with NCI exemption flag Y and an applied rate of -0.50000%
    When the account is processed
    Then the applied rate is 0.00000% and the accrued amount is 0.00000
    And the audit reason is EXEMPTION_APPLIED

  Scenario: TC-020 balance sign transition keeps ledgers separate
    Given Day 1 has a positive balance of EUR 100,000.00 and Day 2 has a negative balance of EUR -20,000.00
    When both days are processed
    Then Day 1 produces an NCI fee of 1.37
    And Day 2 is routed to the debit overdraft path and produces no NCI
    And the two amounts are never netted

  Scenario: TC-021 unauthorised overdraft
    Given a balance of HKD -20,000.00 on an account without overdraft eligibility
    When the account is processed
    Then the credit accrual is 0.00000
    And the exception code is UNAUTHORIZED_OVERDRAFT_DETECTED
