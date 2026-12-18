import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Adjustment, AdjustmentResponse, Scenario } from '../api/types';
import { money, stored5 } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader } from '../components/ui';

interface Form {
  accountId: string;
  valueDate: string;
  postingDate: string;
  deltaBalance: number;
  reasonCode: string;
  idempotencyKey: string;
  schemeCode: string;
}

const BLANK: Form = {
  accountId: 'ACC-022',
  valueDate: '2026-03-01',
  postingDate: '2026-03-04',
  deltaBalance: 50000,
  reasonCode: 'BACKDATED_DEPOSIT',
  idempotencyKey: 'UI-TC-022',
  schemeCode: 'SCH-HKD-C-05'
};

export function AdjustmentsPage() {
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [scenarioId, setScenarioId] = useState('TC-022');
  const [form, setForm] = useState<Form>(BLANK);
  const [outcome, setOutcome] = useState<AdjustmentResponse | null>(null);
  const [journal, setJournal] = useState<Adjustment[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [working, setWorking] = useState(false);
  const [loading, setLoading] = useState(true);

  const opsScenarios = scenarios.filter((scenario) => scenario.cases.some((c) => c.kind === 'ADJUSTMENT'));

  const reload = useCallback(async () => {
    setLoading(true);
    try {
      setJournal(await api.adjustments());
    } catch (failure) {
      setError(failure);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    api.scenarios()
      .then((registry) => {
        setScenarios(registry.scenarios);
        const tc022 = registry.scenarios.find((s) => s.id === 'TC-022');
        const ops = tc022?.cases.find((c) => c.kind === 'ADJUSTMENT')?.ops;
        if (ops) {
          setForm({
            accountId: 'ACC-022',
            valueDate: ops.valueDate ?? '2026-03-01',
            postingDate: ops.postingDate ?? '2026-03-04',
            deltaBalance: ops.deltaBalance ?? 50000,
            reasonCode: ops.reasonCode ?? 'BACKDATED_DEPOSIT',
            idempotencyKey: 'UI-TC-022',
            schemeCode: 'SCH-HKD-C-05'
          });
        }
      })
      .catch(setError);
    void reload();
  }, [reload]);

  function update<K extends keyof Form>(key: K, value: Form[K]) {
    setForm((current) => ({ ...current, [key]: value }));
    setOutcome(null);
  }

  function loadScenario(id: string) {
    setScenarioId(id);
    const scenario = scenarios.find((s) => s.id === id);
    const ops = scenario?.cases.find((c) => c.kind === 'ADJUSTMENT')?.ops;
    if (ops) {
      setForm({
        accountId: id === 'TC-023' ? 'ACC-023' : 'ACC-022',
        valueDate: ops.valueDate ?? '2026-03-01',
        postingDate: ops.postingDate ?? '2026-03-04',
        deltaBalance: ops.deltaBalance ?? 50000,
        reasonCode: ops.reasonCode ?? 'BACKDATED_DEPOSIT',
        idempotencyKey: `UI-${id}`,
        schemeCode: 'SCH-HKD-C-05'
      });
    }
    setOutcome(null);
    setError(null);
  }

  async function submit() {
    setWorking(true);
    setError(null);
    try {
      const response = await api.postAdjustment({
        accountId: form.accountId,
        valueDate: form.valueDate,
        postingDate: form.postingDate,
        deltaBalance: form.deltaBalance,
        reasonCode: form.reasonCode,
        idempotencyKey: form.idempotencyKey,
        schemeCode: form.schemeCode
      });
      setOutcome(response);
      await reload();
    } catch (failure) {
      setError(failure);
    } finally {
      setWorking(false);
    }
  }

  return (
    <>
      <PageHeader
        index="03 / BACKDATING"
        title="Adjustments"
        kicker="Replay a historical value date, recompute the affected days and post only the delta. Idempotency keys make replays return the existing record instead of duplicating it."
        actions={<Badge tone="dark">{opsScenarios.length} operation scenarios</Badge>}
      />

      {error ? <ErrorBanner error={error} /> : null}

      <div className="split">
        <div className="stack">
          <Card title="Scenario" meta="TC-022 / TC-023" black>
            <div className="field">
              <label htmlFor="ops-scenario">Load an operation scenario</label>
              <select
                id="ops-scenario"
                data-testid="ops-scenario"
                value={scenarioId}
                onChange={(event) => loadScenario(event.target.value)}
              >
                {opsScenarios.map((scenario) => (
                  <option key={scenario.id} value={scenario.id}>
                    {scenario.id} · {scenario.title}
                  </option>
                ))}
              </select>
              <span className="hint">
                Reusing the idempotency key demonstrates replay suppression on the second submission.
              </span>
            </div>
          </Card>

          <Card title="Backdated adjustment" meta={form.accountId}>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="adj-account">Account</label>
                <input
                  id="adj-account"
                  value={form.accountId}
                  onChange={(event) => update('accountId', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adj-scheme">Scheme</label>
                <input
                  id="adj-scheme"
                  value={form.schemeCode}
                  onChange={(event) => update('schemeCode', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adj-value">Value date</label>
                <input
                  id="adj-value"
                  type="date"
                  data-testid="value-date"
                  value={form.valueDate}
                  onChange={(event) => update('valueDate', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adj-posting">Posting date</label>
                <input
                  id="adj-posting"
                  type="date"
                  value={form.postingDate}
                  onChange={(event) => update('postingDate', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="adj-delta">Delta balance</label>
                <input
                  id="adj-delta"
                  type="number"
                  step="0.01"
                  data-testid="delta-balance"
                  value={form.deltaBalance}
                  onChange={(event) => update('deltaBalance', Number(event.target.value))}
                />
              </div>
              <div className="field">
                <label htmlFor="adj-reason">Reason code</label>
                <input
                  id="adj-reason"
                  value={form.reasonCode}
                  onChange={(event) => update('reasonCode', event.target.value)}
                />
              </div>
              <div className="field span-2">
                <label htmlFor="adj-key">Idempotency key</label>
                <input
                  id="adj-key"
                  data-testid="idempotency-key"
                  value={form.idempotencyKey}
                  onChange={(event) => update('idempotencyKey', event.target.value)}
                />
                <span className="hint">Identical keys are resolved to the existing adjustment.</span>
              </div>
            </div>

            <div className="btn-row" style={{ marginTop: 18 }}>
              <button className="btn btn-primary" data-testid="adjust-submit" onClick={submit} disabled={working}>
                {working ? 'Posting…' : 'Post adjustment'}
              </button>
            </div>
          </Card>

          {outcome ? (
            <div className={outcome.duplicateSuppressed ? 'alert' : 'alert ok'}>
              <div className="alert-title">
                {outcome.duplicateSuppressed ? 'Duplicate suppressed' : 'Adjustment posted'}
                <span data-testid="duplicate-flag" style={{ display: 'none' }}>
                  {outcome.duplicateSuppressed ? 'DUPLICATE' : 'POSTED'}
                </span>
              </div>
              Delta{' '}
              <strong data-testid="adjust-delta">{stored5(outcome.adjustment.deltaAmount)}</strong> over{' '}
              {outcome.replayedDays} replayed day(s).{outcome.duplicateSuppressed ? ' No new movement created.' : ''}
            </div>
          ) : null}
        </div>

        <div className="stack">
          {loading ? <Loading label="Loading journal" /> : null}

          <Card title="Adjustment journal" meta={`${journal.length} record(s)`} tight>
            {journal.length === 0 && !loading ? (
              <Empty>No adjustments posted yet.</Empty>
            ) : (
              <div className="table-wrap">
                <table className="data" data-testid="journal">
                  <thead>
                    <tr>
                      <th>Account</th>
                      <th>Value date</th>
                      <th>Posted</th>
                      <th className="num">Original</th>
                      <th className="num">Revised</th>
                      <th className="num">Delta</th>
                      <th>Reason</th>
                    </tr>
                  </thead>
                  <tbody>
                    {journal.map((row) => (
                      <tr key={row.adjustmentId}>
                        <td>{row.accountId}</td>
                        <td className="mono">{row.valueDate}</td>
                        <td className="mono">{row.postingDate}</td>
                        <td className="num">{stored5(row.originalAccrual)}</td>
                        <td className="num">{stored5(row.revisedAccrual)}</td>
                        <td className="num">{stored5(row.deltaAmount)}</td>
                        <td className="small muted">{row.reasonCode}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>

          <Card title="Controls" meta="FR-09 / FR-11">
            <ul className="small muted" style={{ margin: 0, paddingLeft: 18, lineHeight: 1.8 }}>
              <li>Original daily accruals are never modified; only the net delta is journalled.</li>
              <li>
                Delta = Σ(revised − original) replayed from the value date to the day before the posting date.
              </li>
              <li>Every attempt is audited, including suppressed duplicates.</li>
              <li>Posting date defaults to value date + 3 days when omitted.</li>
            </ul>
            {outcome ? (
              <div className="small muted" style={{ marginTop: 12 }}>
                Instruction total: {money(outcome.adjustment.deltaAmount)} · key{' '}
                <span className="mono">{outcome.adjustment.idempotencyKey.slice(0, 12)}…</span>
              </div>
            ) : null}
          </Card>
        </div>
      </div>
    </>
  );
}
