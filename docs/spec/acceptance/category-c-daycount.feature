Feature: Day-count conventions and calendar intervals
  Denominators, leap years, weekend accrual and mid-interval splitting.

  Scenario: TC-012 option A full month 30/360
    Given HKD 100,000.00 at 6.00000% under day option A
    When 30 calendar days are accrued
    Then the denominator is 360
    And the contractual analytical result is used
    And the stored accrual is 500.00000

  Scenario Outline: TC-013 option C leap-year denominator
    Given HKD 100,000.00 at 5.00000% under day option C
    When 1 day is accrued on <date>
    Then the denominator is <denominator>
    And the stored accrual is <stored>

    Examples:
      | date       | denominator | stored   |
      | 2025-07-15 | 365         | 13.69863 |
      | 2024-07-15 | 366         | 13.66120 |

  Scenario: TC-014 option E fixed denominator in a leap year
    Given GBP 100,000.00 at 4.50000% under day option E
    When 1 day is accrued on 2024-02-29
    Then the denominator is 365 and the stored accrual is 12.32876
    And the display amount is 12.33

  Scenario: TC-015 weekend three-day interval
    Given HKD 100,000.00 at 5.00000% under day option C
    When the processing date is Friday 2021-11-05 and the next processing date is Monday 2021-11-08
    Then 3 calendar days accrue
    And the stored accrual is 41.09589 and the display amount is 41.10

  Scenario: TC-016 mid-weekend rate change splits the interval
    Given HKD 100,000.00 and a weekend interval of Friday to Monday
    And the rate changes from 4.00000% on Friday to 5.00000% for Saturday and Sunday
    When the interval is processed
    Then the engine creates two sub-intervals: 1 day at 4.00000% and 2 days at 5.00000%
    And the subtotals are 10.95890 and 27.39726
    And the stored accrual is 38.35616 and the display amount is 38.36
