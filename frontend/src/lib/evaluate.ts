import type { CalculationResult, Expectation } from '../api/types';

export interface Check {
  label: string;
  expected: string;
  actual: string;
  ok: boolean;
}

export interface Verdict {
  pass: boolean;
  checks: Check[];
}

const STORED_TOLERANCE = 0.000005;
const RATE_TOLERANCE = 1e-12;

function numericCheck(label: string, expected: number | undefined, actual: number | undefined,
                      tolerance: number, digits = 5): Check | null {
  if (expected === undefined) {
    return null;
  }
  const actualValue = actual ?? NaN;
  return {
    label,
    expected: expected.toFixed(digits),
    actual: Number.isNaN(actualValue) ? '—' : actualValue.toFixed(digits),
    ok: Math.abs(actualValue - expected) <= tolerance
  };
}

/** Compares a live calculation against the scenario's documented oracle. */
export function evaluateResult(result: CalculationResult, expected?: Expectation): Verdict {
  const checks: Check[] = [];

  if (!expected) {
    return { pass: true, checks };
  }

  const stored = numericCheck('Stored accrual (5 dp)', expected.stored, result.dailyAccrualStored, STORED_TOLERANCE);
  if (stored) checks.push(stored);

  const display = numericCheck('Display amount (2 dp)', expected.display, result.displayAmount, 0.005, 2);
  if (display) checks.push(display);

  if (expected.dailyFactor !== undefined) {
    checks.push({
      label: 'Daily factor (14 dp)',
      expected: expected.dailyFactor,
      actual: result.dailyRateFactor,
      ok: result.dailyRateFactor === expected.dailyFactor
    });
  }

  const rate = numericCheck('Applied rate', expected.appliedRate, result.appliedRate, RATE_TOLERANCE, 8);
  if (rate) checks.push(rate);

  if (expected.interestType !== undefined) {
    checks.push({
      label: 'Interest type',
      expected: expected.interestType,
      actual: result.interestType,
      ok: result.interestType === expected.interestType
    });
  }

  const fee = numericCheck('NCI fee (2 dp)', expected.nciFee, result.nciFee, 0.005, 2);
  if (fee) checks.push(fee);

  if (expected.exceptionCode !== undefined) {
    checks.push({
      label: 'Exception code',
      expected: expected.exceptionCode,
      actual: result.exceptionCode ?? 'none',
      ok: result.exceptionCode === expected.exceptionCode
    });
  }

  if (expected.ruleAssertion?.includes('PRIOR_FIXING_APPLIED')) {
    const warnings = (result.warnings ?? []).join(', ');
    checks.push({
      label: 'Audit warning',
      expected: 'PRIOR_FIXING_APPLIED',
      actual: warnings || 'none',
      ok: warnings.includes('PRIOR_FIXING_APPLIED')
    });
  }

  return { pass: checks.every((check) => check.ok), checks };
}
