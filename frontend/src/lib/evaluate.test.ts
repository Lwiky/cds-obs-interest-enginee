import { describe, expect, it } from 'vitest';
import type { CalculationResult, Expectation } from '../api/types';
import { evaluateResult } from './evaluate';

function result(overrides: Partial<CalculationResult> = {}): CalculationResult {
  return {
    accountId: 'ACC-001',
    currency: 'USD',
    calculationDate: '2026-03-09',
    resolvedSchemeId: 'SCH-001',
    dayCountMethod: 'Actual/360',
    daysInYear: 360,
    elapsedDays: 1,
    tierMethod: 'MULTI_STEP',
    calcMode: 'SIMPLE',
    appliedRate: 0.05,
    dailyRateFactor: '0.00013888888889',
    rawCalculatedAmount: '172.60273333',
    dailyAccrualStored: 172.60273,
    displayAmount: 172.6,
    interestType: 'CREDIT',
    reconciliationStatus: 'MATCHED',
    breakdown: {
      resolution: { winner: 'SCH-001', chain: [] },
      pricing: {
        sourceRateCode: 'USD-1M',
        sourceRate: 0.05,
        marginPct: 0,
        marginAdditive: 0,
        baseRate: 0.05,
        variancePct: 0,
        tierSpread: 0,
        bonusSpread: 0,
        derivedRate: 0.05,
        appliedRate: 0.05,
        clamped: false,
        fallbackApplied: false
      },
      tierSlices: [],
      factor: { dayOption: 'B', denominator: 360, elapsedDays: 1, dailyFactor: '0.00013888888889', openingAccrualBasis: 0 },
      segments: [],
      amounts: { raw: '172.60273333', stored: 172.60273, display: 172.6 }
    },
    ...overrides
  };
}

describe('evaluateResult', () => {
  it('passes through when the scenario carries no expectations', () => {
    const verdict = evaluateResult(result());
    expect(verdict.pass).toBe(true);
    expect(verdict.checks).toHaveLength(0);
  });

  it('confirms exact stored and display figures', () => {
    const expected: Expectation = { stored: 172.60273, display: 172.6 };
    const verdict = evaluateResult(result(), expected);
    expect(verdict.pass).toBe(true);
    expect(verdict.checks.map((c) => c.label)).toEqual(['Stored accrual (5 dp)', 'Display amount (2 dp)']);
    expect(verdict.checks.every((c) => c.ok)).toBe(true);
  });

  it('allows the five-decimal tolerance band', () => {
    const verdict = evaluateResult(result({ dailyAccrualStored: 172.602734 }), { stored: 172.60273 });
    expect(verdict.pass).toBe(true);
  });

  it('fails when the stored figure is off by more than the tolerance', () => {
    const verdict = evaluateResult(result({ dailyAccrualStored: 172.60274 }), { stored: 172.60273 });
    expect(verdict.pass).toBe(false);
    expect(verdict.checks[0].ok).toBe(false);
    expect(verdict.checks[0].expected).toBe('172.60273');
    expect(verdict.checks[0].actual).toBe('172.60274');
  });

  it('compares the daily factor as a literal string', () => {
    const passing = evaluateResult(result(), { dailyFactor: '0.00013888888889' });
    expect(passing.pass).toBe(true);
    const failing = evaluateResult(result(), { dailyFactor: '0.00013888888890' });
    expect(failing.pass).toBe(false);
  });

  it('checks interest type and exception code', () => {
    const nci = result({ interestType: 'NCI', nciFee: 3.42, exceptionCode: 'NEGATIVE_BALANCE' });
    const verdict = evaluateResult(nci, {
      interestType: 'NCI',
      nciFee: 3.42,
      exceptionCode: 'NEGATIVE_BALANCE'
    });
    expect(verdict.pass).toBe(true);
    expect(verdict.checks.map((c) => c.label)).toContain('Exception code');
  });

  it('asserts the prior-fixing audit warning', () => {
    const withWarning = result({ warnings: ['PRIOR_FIXING_APPLIED'] });
    const passing = evaluateResult(withWarning, { ruleAssertion: 'PRIOR_FIXING_APPLIED' });
    expect(passing.pass).toBe(true);

    const failing = evaluateResult(result({ warnings: [] }), { ruleAssertion: 'PRIOR_FIXING_APPLIED' });
    expect(failing.pass).toBe(false);
    expect(failing.checks[0].actual).toBe('none');
  });
});
