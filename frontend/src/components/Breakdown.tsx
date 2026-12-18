import type { CalculationResult } from '../api/types';
import { money, pct, stored5 } from '../lib/format';
import { Badge, Card } from './ui';

function upper(value?: number | null) {
  return value === null || value === undefined ? 'open' : money(value);
}

/** Full audit trail of a calculation: resolution, pricing, slices, factor, segments. */
export function Breakdown({ result }: { result: CalculationResult }) {
  const { breakdown } = result;
  const pricing = breakdown.pricing;

  return (
    <div className="stack">
      <div className="amounts">
        <div className="amount big">
          <div className="amount-label">Stored accrual · 5 dp</div>
          <div className="amount-value" data-testid="stored">
            {stored5(result.dailyAccrualStored)}
          </div>
          <div className="amount-note">truncated toward zero, persisted to the ledger</div>
        </div>
        <div className="amount">
          <div className="amount-label">Display / payout · 2 dp</div>
          <div className="amount-value" data-testid="display">
            {money(result.displayAmount)}
          </div>
          <div className="amount-note">half-up presentment in {result.currency}</div>
        </div>
        <div className="amount">
          <div className="amount-label">Raw calculation</div>
          <div className="amount-value" data-testid="raw" style={{ fontSize: 13 }}>
            {result.rawCalculatedAmount}
          </div>
          <div className="amount-note">arbitrary precision, pre-truncation</div>
        </div>
      </div>

      <Card title="Scheme resolution" meta={breakdown.resolution.winner} black>
        <ul className="chain" data-testid="resolution">
          {breakdown.resolution.chain.map((step) => (
            <li key={step.rule} className={step.applied ? 'applied' : ''}>
              <span className="dot" />
              <span>
                <span className="rule">{step.rule}</span>
                <span className="muted small"> · {step.candidate}</span>
                <span className="muted small" style={{ display: 'block', marginTop: 2 }}>
                  {step.reason}
                </span>
              </span>
              <Badge tone={step.applied ? 'pass' : 'neutral'}>
                {step.applied ? 'applied' : 'skipped'}
              </Badge>
            </li>
          ))}
        </ul>
      </Card>

      <Card
        title="Rate composition · four layers"
        meta={
          <span>
            {pricing.clamped ? <Badge tone="red">clamped</Badge> : null}{' '}
            {pricing.fallbackApplied ? <Badge tone="warn">fallback</Badge> : null}
          </span>
        }
      >
        <div className="layer">
          <span className="layer-tag">L1</span>
          <span className="layer-name">
            Source fixing
            <small>{pricing.sourceRateCode}</small>
          </span>
          <span className="layer-value">{pct(pricing.sourceRate)}</span>
        </div>
        <div className="layer">
          <span className="layer-tag">L2</span>
          <span className="layer-name">
            Base margin
            <small>
              x (1 + {pct(pricing.marginPct)}) + {pct(pricing.marginAdditive)}
            </small>
          </span>
          <span className="layer-value">{pct(pricing.baseRate)}</span>
        </div>
        <div className="layer">
          <span className="layer-tag">L3</span>
          <span className="layer-name">
            Tier variance and spread
            <small>
              x (1 + {pct(pricing.variancePct)}) + {pct(pricing.tierSpread)} + bonus{' '}
              {pct(pricing.bonusSpread)}
            </small>
          </span>
          <span className="layer-value">{pct(pricing.derivedRate)}</span>
        </div>
        <div className="layer final">
          <span className="layer-tag">L4</span>
          <span className="layer-name">
            Clamp to bounds
            <small>
              floor {pct(pricing.floorRate)} · cap {pct(pricing.capRate)}
            </small>
          </span>
          <span className="layer-value" data-testid="applied-rate">
            {pct(pricing.appliedRate)}
          </span>
        </div>
      </Card>

      <Card
        title={result.tierMethod === 'MULTI_STEP' ? 'Tier slices' : 'Located tier'}
        meta={`${result.tierMethod.replace('_', ' ')} · ${result.calcMode}`}
      >
        {breakdown.tierSlices.length === 0 ? (
          <div className="muted small">No tier slice — the balance was routed out of the credit engine.</div>
        ) : (
          <div className="table-wrap">
            <table className="data">
              <thead>
                <tr>
                  <th>Tier</th>
                  <th>Band</th>
                  <th className="num">Slice balance</th>
                  <th className="num">Rate</th>
                  <th className="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                {breakdown.tierSlices.map((slice) => (
                  <tr key={slice.index}>
                    <td className="mono">T{slice.index}</td>
                    <td className="mono small">
                      {money(slice.lower)} – {upper(slice.upper)}
                    </td>
                    <td className="num">{money(slice.sliceBalance)}</td>
                    <td className="num">{pct(slice.rate)}</td>
                    <td className="num">{slice.amount.toFixed(9)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <div className="grid grid-2">
        <Card title="Factor derivation" meta={`Method ${breakdown.factor.dayOption}`}>
          <dl className="kv">
            <div>
              <dt>Denominator</dt>
              <dd data-testid="denominator">{breakdown.factor.denominator}</dd>
            </div>
            <div>
              <dt>Elapsed days</dt>
              <dd>{breakdown.factor.elapsedDays}</dd>
            </div>
            <div>
              <dt>Daily factor</dt>
              <dd data-testid="daily-factor">{breakdown.factor.dailyFactor}</dd>
            </div>
            <div>
              <dt>Compound factor</dt>
              <dd>{breakdown.factor.compoundFactor ?? '—'}</dd>
            </div>
            <div>
              <dt>Opening accrual basis</dt>
              <dd>{money(breakdown.factor.openingAccrualBasis)}</dd>
            </div>
            <div>
              <dt>Interest type</dt>
              <dd>{result.interestType}</dd>
            </div>
          </dl>
          {result.nciFee !== undefined ? (
            <div className="alert" style={{ marginTop: 14 }}>
              <div className="alert-title">Negative credit interest</div>
              Customer charge {money(result.nciFee)} {result.currency}, classified NCI_CHARGE and never
              netted against credit interest.
            </div>
          ) : null}
        </Card>

        <Card title="Interval segments" meta={`${breakdown.segments.length} segment(s)`}>
          <div className="table-wrap">
            <table className="data" data-testid="segments">
              <thead>
                <tr>
                  <th>From</th>
                  <th>To</th>
                  <th className="num">Days</th>
                  <th className="num">Rate</th>
                  <th className="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                {breakdown.segments.map((segment) => (
                  <tr key={`${segment.from}-${segment.to}`}>
                    <td className="mono">{segment.from}</td>
                    <td className="mono">{segment.to}</td>
                    <td className="num">{segment.days}</td>
                    <td className="num">{pct(segment.appliedRate)}</td>
                    <td className="num">{money(segment.amount)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      </div>
    </div>
  );
}
