import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { CalculationResult } from '../api/types';
import { Breakdown } from './Breakdown';

function fixture(overrides: Partial<CalculationResult> = {}): CalculationResult {
  return {
    accountId: 'ACC-003',
    currency: 'USD',
    calculationDate: '2026-03-09',
    resolvedSchemeId: 'SCH-TIERED',
    dayCountMethod: 'Actual/360',
    daysInYear: 360,
    elapsedDays: 1,
    tierMethod: 'MULTI_STEP',
    calcMode: 'SIMPLE',
    appliedRate: 0.04,
    locatedTier: { tierIndex: 2, lower: 100000, upper: 300000, rate: 0.04 },
    dailyRateFactor: '0.00011111111111',
    rawCalculatedAmount: '134.64064000',
    dailyAccrualStored: 134.64064,
    displayAmount: 134.64,
    interestType: 'CREDIT',
    reconciliationStatus: 'MATCHED',
    breakdown: {
      resolution: {
        winner: 'SCH-TIERED',
        chain: [
          { rule: 'ACCOUNT_OVERRIDE', candidate: 'none', applied: false, reason: 'no override in force' },
          { rule: 'SEGMENT', candidate: 'SCH-TIERED', applied: true, reason: 'segment default' }
        ]
      },
      pricing: {
        sourceRateCode: 'USD-1M',
        sourceRate: 0.0525,
        marginPct: 0,
        marginAdditive: 0,
        baseRate: 0.0525,
        variancePct: 0,
        tierSpread: -0.0125,
        bonusSpread: 0,
        derivedRate: 0.04,
        appliedRate: 0.04,
        clamped: false,
        fallbackApplied: false
      },
      tierSlices: [
        { index: 1, lower: 0, upper: 100000, rate: 0.05, sliceBalance: 100000, amount: 13.888888889 },
        { index: 2, lower: 100000, upper: 300000, rate: 0.04, sliceBalance: 200000, amount: 22.222222222 },
        { index: 3, lower: 300000, upper: 450000, rate: 0.03, sliceBalance: 150000, amount: 12.5 }
      ],
      factor: {
        dayOption: 'B',
        denominator: 360,
        elapsedDays: 1,
        dailyFactor: '0.00011111111111',
        openingAccrualBasis: 0
      },
      segments: [{ from: '2026-03-08', to: '2026-03-09', days: 1, appliedRate: 0.04, amount: 134.64064 }],
      amounts: { raw: '134.64064000', stored: 134.64064, display: 134.64 }
    },
    ...overrides
  };
}

describe('Breakdown', () => {
  it('shows the stored and display amounts at their mandated precision', () => {
    render(<Breakdown result={fixture()} />);
    expect(screen.getByTestId('stored')).toHaveTextContent('134.64064');
    expect(screen.getByTestId('display')).toHaveTextContent('134.64');
    expect(screen.getByTestId('raw')).toHaveTextContent('134.64064000');
  });

  it('renders the resolution chain with applied and skipped steps', () => {
    render(<Breakdown result={fixture()} />);
    const chain = screen.getByTestId('resolution');
    expect(chain).toHaveTextContent('ACCOUNT_OVERRIDE');
    expect(chain).toHaveTextContent('skipped');
    expect(chain).toHaveTextContent('SEGMENT');
    expect(chain).toHaveTextContent('applied');
  });

  it('applies the derived rate and shows the four pricing layers', () => {
    render(<Breakdown result={fixture()} />);
    expect(screen.getByTestId('applied-rate')).toHaveTextContent('4.00000%');
    expect(screen.getByText('Source fixing')).toBeInTheDocument();
    expect(screen.getByText('Clamp to bounds')).toBeInTheDocument();
  });

  it('renders each tier slice band and amount', () => {
    render(<Breakdown result={fixture()} />);
    const table = screen.getByText('Tier slices').closest('.card');
    expect(table).not.toBeNull();
    expect(table).toHaveTextContent('T1');
    expect(table).toHaveTextContent('T3');
    expect(table).toHaveTextContent('13.888888889');
    expect(table).toHaveTextContent('450,000.00');
  });

  it('reports the day-count factor and denominator', () => {
    render(<Breakdown result={fixture()} />);
    expect(screen.getByTestId('daily-factor')).toHaveTextContent('0.00011111111111');
    expect(screen.getByTestId('denominator')).toHaveTextContent('360');
  });

  it('explains the NCI charge when credit interest is negative', () => {
    const nci = fixture({
      interestType: 'NCI',
      nciFee: 12.34,
      breakdown: { ...fixture().breakdown, tierSlices: [] }
    });
    render(<Breakdown result={nci} />);
    expect(screen.getByText('Negative credit interest')).toBeInTheDocument();
    expect(screen.getByText(/Customer charge 12.34 USD/)).toBeInTheDocument();
    expect(screen.getByText(/routed out of the credit engine/)).toBeInTheDocument();
  });
});
