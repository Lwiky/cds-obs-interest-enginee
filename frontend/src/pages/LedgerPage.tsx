import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Account, CapitalizationResponse, LedgerView } from '../api/types';
import { money, pct, stored5 } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader, Stat } from '../components/ui';

export function LedgerPage() {
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [accountId, setAccountId] = useState('ACC-TC024');
  const [ledger, setLedger] = useState<LedgerView | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(false);
  const [periodStart, setPeriodStart] = useState('2026-02-01');
  const [periodEnd, setPeriodEnd] = useState('2026-02-28');
  const [capitalized, setCapitalized] = useState<CapitalizationResponse | null>(null);
  const [working, setWorking] = useState(false);

  const load = useCallback(async (id: string) => {
    if (!id) {
      return;
    }
    setLoading(true);
    setError(null);
    try {
      setLedger(await api.ledger(id));
    } catch (failure) {
      setError(failure);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    api.accounts()
      .then((list) => {
        setAccounts(list);
        if (!list.some((account) => account.accountId === 'ACC-TC024') && list.length > 0) {
          setAccountId(list[0].accountId);
        }
      })
      .catch(setError);
  }, []);

  useEffect(() => {
    setCapitalized(null);
    void load(accountId);
  }, [accountId, load]);

  async function capitalize() {
    setWorking(true);
    setError(null);
    try {
      const outcome = await api.capitalize({ accountId, periodStart, periodEnd });
      setCapitalized(outcome);
      await load(accountId);
    } catch (failure) {
      setError(failure);
    } finally {
      setWorking(false);
    }
  }

  const proof = capitalized?.reconciliation ?? ledger?.reconciliation;

  return (
    <>
      <PageHeader
        index="02 / LEDGER"
        title="Accrual ledger"
        kicker="Daily positions are immutable. The running position equals accruals plus adjustments minus capitalised payouts, and every business date carries a roll-forward proof."
        actions={
          <button className="btn btn-ghost" onClick={() => void load(accountId)}>
            Refresh
          </button>
        }
      />

      {error ? <ErrorBanner error={error} /> : null}

      <div className="grid grid-4" style={{ marginBottom: 20 }}>
        <div className="field">
          <label htmlFor="ledger-account">Account</label>
          <select
            id="ledger-account"
            data-testid="ledger-account"
            value={accountId}
            onChange={(event) => setAccountId(event.target.value)}
          >
            {accounts.map((account) => (
              <option key={account.accountId} value={account.accountId}>
                {account.accountId}
              </option>
            ))}
          </select>
        </div>
        <Stat label="Position" value={stored5(ledger?.position)} note="accruals + adjustments − capitalised" accent />
        <Stat label="Pre-capitalisation" value={stored5(ledger?.openingPosition)} note="accruals + adjustments before payout" />
        <Stat
          label="Proof"
          value={proof ? proof.status : '—'}
          note={proof ? `residual ${stored5(proof.residual)} (tolerance ${proof.tolerance})` : 'no proof yet'}
        />
      </div>

      {loading ? <Loading label="Loading ledger" /> : null}

      {ledger ? (
        <div className="stack">
          <Card title="Daily accrual positions" meta="5 dp stored" tight>
            {ledger.accruals.length === 0 ? (
              <Empty>No accruals for this account yet. Run an end-of-day calculation.</Empty>
            ) : (
              <div className="table-wrap">
                <table className="data" data-testid="accrual-table">
                  <thead>
                    <tr>
                      <th>Accrual</th>
                      <th>Date</th>
                      <th className="num">Day-end balance</th>
                      <th className="num">Applied rate</th>
                      <th className="num">Factor (14 dp)</th>
                      <th className="num">Accrued (5 dp)</th>
                      <th>Type</th>
                    </tr>
                  </thead>
                  <tbody>
                    {ledger.accruals.map((row) => (
                      <tr key={row.accrualId}>
                        <td className="mono small">{row.accrualId.slice(0, 8)}</td>
                        <td className="mono">{row.accrualDate}</td>
                        <td className="num">{money(row.dayEndBalance)}</td>
                        <td className="num">{pct(row.appliedRate)}</td>
                        <td className="num">{row.dailyFactor}</td>
                        <td className="num">{stored5(row.accruedAmount)}</td>
                        <td>
                          <Badge tone={row.interestType === 'NCI' ? 'warn' : 'neutral'}>
                            {row.interestType}
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>

          <div className="grid grid-2">
            <Card title="Capitalise period" meta={accountId} black>
              <div className="form-grid">
                <div className="field">
                  <label htmlFor="period-start">Period start</label>
                  <input
                    id="period-start"
                    type="date"
                    value={periodStart}
                    onChange={(event) => setPeriodStart(event.target.value)}
                  />
                </div>
                <div className="field">
                  <label htmlFor="period-end">Period end</label>
                  <input
                    id="period-end"
                    type="date"
                    value={periodEnd}
                    onChange={(event) => setPeriodEnd(event.target.value)}
                  />
                </div>
              </div>
              <div className="btn-row" style={{ marginTop: 16 }}>
                <button className="btn btn-primary" data-testid="capitalize" onClick={capitalize} disabled={working}>
                  {working ? 'Posting…' : 'Capitalise period'}
                </button>
              </div>
              <p className="small muted" style={{ marginTop: 12 }}>
                Emits exactly one CAPITALIZE instruction per account and period. Repeating the action returns
                the existing instruction without creating a second movement.
              </p>
            </Card>

            <Card title="Roll-forward proof" meta={proof?.status ?? '—'}>
              {proof ? (
                <dl className="kv">
                  <div>
                    <dt>Opening</dt>
                    <dd>{stored5(proof.opening)}</dd>
                  </div>
                  <div>
                    <dt>Daily accruals</dt>
                    <dd>{stored5(proof.accruals)}</dd>
                  </div>
                  <div>
                    <dt>Adjustments</dt>
                    <dd>{stored5(proof.adjustments)}</dd>
                  </div>
                  <div>
                    <dt>Capitalised</dt>
                    <dd>{stored5(proof.capitalized)}</dd>
                  </div>
                  <div>
                    <dt>Closing</dt>
                    <dd data-testid="closing-position">{stored5(proof.closing)}</dd>
                  </div>
                  <div>
                    <dt>Residual</dt>
                    <dd>{stored5(proof.residual)}</dd>
                  </div>
                </dl>
              ) : (
                <Empty>No reconciliation record yet.</Empty>
              )}
              {proof ? (
                <div style={{ marginTop: 14 }}>
                  <Badge tone={proof.status === 'BALANCED' ? 'pass' : 'fail'}>
                    <span data-testid="proof-status">{proof.status}</span>
                  </Badge>
                </div>
              ) : null}
              {capitalized ? (
                <div className="alert ok" style={{ marginTop: 14 }}>
                  <div className="alert-title">
                    {capitalized.duplicateSuppressed ? 'Duplicate suppressed' : 'Instruction posted'}
                  </div>
                  Capitalised <strong data-testid="capitalized">{money(capitalized.capitalizedAmount)}</strong>{' '}
                  · closing {money(capitalized.closingPosition)}
                </div>
              ) : null}
            </Card>
          </div>

          <div className="grid grid-2">
            <Card title="Adjustment journal" meta={`${ledger.adjustments.length} record(s)`} tight>
              {ledger.adjustments.length === 0 ? (
                <Empty>No adjustments.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="data">
                    <thead>
                      <tr>
                        <th>Value date</th>
                        <th>Posted</th>
                        <th className="num">Delta</th>
                        <th>Reason</th>
                      </tr>
                    </thead>
                    <tbody>
                      {ledger.adjustments.map((row) => (
                        <tr key={row.adjustmentId}>
                          <td className="mono">{row.valueDate}</td>
                          <td className="mono">{row.postingDate}</td>
                          <td className="num">{stored5(row.deltaAmount)}</td>
                          <td className="small muted">{row.reasonCode}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>

            <Card title="Posting instructions" meta={`${ledger.postings.length} instruction(s)`} tight>
              {ledger.postings.length === 0 ? (
                <Empty>No postings.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="data">
                    <thead>
                      <tr>
                        <th>Period</th>
                        <th className="num">Total</th>
                        <th>Type</th>
                        <th>Status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {ledger.postings.map((row) => (
                        <tr key={row.instructionId}>
                          <td className="mono small">
                            {row.periodStart} → {row.periodEnd}
                          </td>
                          <td className="num">{money(row.totalInterest)}</td>
                          <td className="small">{row.postingType}</td>
                          <td>
                            <Badge tone="neutral">{row.status}</Badge>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>
          </div>
        </div>
      ) : null}
    </>
  );
}
