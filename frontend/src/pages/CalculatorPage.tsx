import { useEffect, useMemo, useState } from 'react';
import { api } from '../api/client';
import type { CalcRequest, CalculationResult, Scenario, ScenarioCase, Scheme } from '../api/types';
import { evaluateResult } from '../lib/evaluate';
import { money, pct, stored5 } from '../lib/format';
import { Badge, Card, ErrorBanner, Loading, PageHeader } from '../components/ui';
import { Breakdown } from '../components/Breakdown';

const BLANK: CalcRequest = {
  accountId: 'ACC-001',
  currency: 'HKD',
  calculationDate: '2001-02-03',
  nextProcessingDate: '2001-02-05',
  dayEndLedgerBalance: 450000,
  totalRelationshipBalance: 450000,
  openingAccruedInterest: 0,
  staff: false,
  nciExemption: false,
  schemeCode: 'SCH-HKD-STD-01',
  overdraftEligible: false
};

export function CalculatorPage() {
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [schemes, setSchemes] = useState<Scheme[]>([]);
  const [scenarioId, setScenarioId] = useState('TC-001');
  const [caseIndex, setCaseIndex] = useState(0);
  const [activeCase, setActiveCase] = useState<ScenarioCase | null>(null);
  const [form, setForm] = useState<CalcRequest>(BLANK);
  const [schedule, setSchedule] = useState<Record<string, string> | undefined>(undefined);
  const [result, setResult] = useState<CalculationResult | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [running, setRunning] = useState(false);
  const [eodMessage, setEodMessage] = useState<string | null>(null);

  const calcScenarios = useMemo(
    () => scenarios.filter((scenario) => scenario.cases.some((c) => c.kind === 'CALCULATION')),
    [scenarios]
  );

  useEffect(() => {
    Promise.all([api.scenarios(), api.schemes()])
      .then(([registry, schemeList]) => {
        setScenarios(registry.scenarios);
        setSchemes(schemeList);
        const first = registry.scenarios.find((s) => s.id === 'TC-001');
        const scenarioCase = first?.cases.find((c) => c.kind === 'CALCULATION');
        if (scenarioCase?.request) {
          setForm({ ...scenarioCase.request });
          setSchedule(scenarioCase.schedule);
          setActiveCase(scenarioCase);
        }
      })
      .catch(setError);
  }, []);

  const verdict = result ? evaluateResult(result, activeCase?.expected) : null;

  function update<K extends keyof CalcRequest>(key: K, value: CalcRequest[K]) {
    setForm((current) => ({ ...current, [key]: value }));
    setResult(null);
    setEodMessage(null);
  }

  function casesOf(id: string): ScenarioCase[] {
    return calcScenarios.find((s) => s.id === id)?.cases.filter((c) => c.kind === 'CALCULATION') ?? [];
  }

  function applyCase(id: string, index: number) {
    const scenarioCase = casesOf(id)[index] ?? null;
    setScenarioId(id);
    setCaseIndex(index);
    setActiveCase(scenarioCase);
    setSchedule(scenarioCase?.schedule);
    if (scenarioCase?.request) {
      setForm({ ...scenarioCase.request });
    }
    setResult(null);
    setEodMessage(null);
    setError(null);
  }

  function loadScenario(id: string) {
    applyCase(id, 0);
  }

  async function run() {
    setRunning(true);
    setError(null);
    setEodMessage(null);
    try {
      setResult(await api.calculate({ ...form, schedule }));
    } catch (failure) {
      setError(failure);
      setResult(null);
    } finally {
      setRunning(false);
    }
  }

  async function runEod() {
    setRunning(true);
    setError(null);
    try {
      const outcome = await api.eod({ ...form, schedule });
      setResult(outcome.calculation);
      setEodMessage(
        `Accrual ${outcome.accrualId.slice(0, 8)} persisted at ${stored5(outcome.persistedStoredAmount)} · ` +
          `reconciliation ${outcome.reconciliation.status}`
      );
    } catch (failure) {
      setError(failure);
    } finally {
      setRunning(false);
    }
  }

  const scenario = calcScenarios.find((s) => s.id === scenarioId);
  const currentCases = casesOf(scenarioId);

  return (
    <>
      <PageHeader
        index="01 / SIMULATION"
        title="Calculation studio"
        kicker="Load one of the 26 golden scenarios, adjust the inputs, and inspect every layer of the decision: scheme resolution, pricing, tier slicing, day-count factor and interval split."
        actions={
          <Badge tone="dark">{calcScenarios.length} calculation scenarios</Badge>
        }
      />

      {error ? <ErrorBanner error={error} /> : null}

      <div className="split">
        <div className="stack">
          <Card title="Scenario" meta="golden presets" black>
            <div className="field">
              <label htmlFor="scenario">Load a specification scenario</label>
              <select
                id="scenario"
                data-testid="scenario-select"
                value={scenarioId}
                onChange={(event) => loadScenario(event.target.value)}
              >
                {calcScenarios.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.id} · {item.title}
                  </option>
                ))}
              </select>
              <span className="hint">
                {scenario?.requirement} · category {scenario?.category}
              </span>
            </div>
            {currentCases.length > 1 ? (
              <div className="field">
                <label htmlFor="case">Sub-case</label>
                <select
                  id="case"
                  data-testid="case-select"
                  value={caseIndex}
                  onChange={(event) => applyCase(scenarioId, Number(event.target.value))}
                >
                  {currentCases.map((item, index) => (
                    <option key={item.label} value={index}>
                      {index + 1}. {item.label}
                    </option>
                  ))}
                </select>
                <span className="hint">
                  {currentCases.length} documented calculation sub-cases in this scenario.
                </span>
              </div>
            ) : null}
            {activeCase?.expected ? (
              <div className="small muted" style={{ marginTop: 12 }}>
                Oracle: stored {activeCase.expected.stored?.toFixed(5) ?? '—'} · display{' '}
                {activeCase.expected.display?.toFixed(2) ?? '—'} · factor{' '}
                {activeCase.expected.dailyFactor ?? '—'}
              </div>
            ) : null}
            {schedule ? (
              <div className="small muted" style={{ marginTop: 8 }} data-testid="schedule">
                Interval schedule:{' '}
                {Object.entries(schedule)
                  .sort(([a], [b]) => a.localeCompare(b))
                  .map(([date, code]) => `${date.slice(5)} → ${code}`)
                  .join(' · ')}
              </div>
            ) : null}
          </Card>

          <Card title="Inputs" meta={form.accountId}>
            <div className="form-grid">
              <div className="field">
                <label htmlFor="accountId">Account</label>
                <input
                  id="accountId"
                  value={form.accountId}
                  onChange={(event) => update('accountId', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="currency">Currency</label>
                <input
                  id="currency"
                  value={form.currency}
                  maxLength={3}
                  onChange={(event) => update('currency', event.target.value.toUpperCase())}
                />
              </div>
              <div className="field">
                <label htmlFor="calculationDate">Processing date</label>
                <input
                  id="calculationDate"
                  type="date"
                  data-testid="calculation-date"
                  value={form.calculationDate}
                  onChange={(event) => update('calculationDate', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="nextProcessingDate">Next processing date</label>
                <input
                  id="nextProcessingDate"
                  type="date"
                  value={form.nextProcessingDate}
                  onChange={(event) => update('nextProcessingDate', event.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor="balance">Day-end ledger balance</label>
                <input
                  id="balance"
                  type="number"
                  step="0.01"
                  data-testid="balance"
                  value={form.dayEndLedgerBalance}
                  onChange={(event) => update('dayEndLedgerBalance', Number(event.target.value))}
                />
              </div>
              <div className="field">
                <label htmlFor="trb">Total relationship balance</label>
                <input
                  id="trb"
                  type="number"
                  step="0.01"
                  value={form.totalRelationshipBalance}
                  onChange={(event) => update('totalRelationshipBalance', Number(event.target.value))}
                />
              </div>
              <div className="field">
                <label htmlFor="opening">Opening accrued interest</label>
                <input
                  id="opening"
                  type="number"
                  step="0.01"
                  value={form.openingAccruedInterest}
                  onChange={(event) => update('openingAccruedInterest', Number(event.target.value))}
                />
              </div>
              <div className="field">
                <label htmlFor="scheme">Scheme</label>
                <select
                  id="scheme"
                  data-testid="scheme-select"
                  value={form.schemeCode}
                  onChange={(event) => update('schemeCode', event.target.value)}
                >
                  {schemes.map((scheme) => (
                    <option key={scheme.schemeId} value={scheme.schemeId}>
                      {scheme.schemeId}
                    </option>
                  ))}
                </select>
              </div>
              <label className="check">
                <input
                  type="checkbox"
                  checked={form.staff}
                  onChange={(event) => update('staff', event.target.checked)}
                />
                Staff salary plan
              </label>
              <label className="check">
                <input
                  type="checkbox"
                  checked={form.nciExemption}
                  onChange={(event) => update('nciExemption', event.target.checked)}
                />
                NCI exemption
              </label>
            </div>

            <div className="btn-row" style={{ marginTop: 18 }}>
              <button className="btn btn-primary" data-testid="run" onClick={run} disabled={running}>
                {running ? 'Calculating…' : 'Run calculation'}
              </button>
              <button className="btn btn-ghost" onClick={runEod} disabled={running}>
                Run end-of-day
              </button>
            </div>
            {eodMessage ? (
              <div className="alert ok" style={{ marginTop: 14 }}>
                <div className="alert-title">Persisted</div>
                {eodMessage}
              </div>
            ) : null}
          </Card>
        </div>

        <div className="stack">
          {!result && !running ? (
            <Card title="Result" meta="awaiting run">
              <div className="empty">
                Select a scenario and run the calculation. The result panel shows stored, display and raw
                amounts plus the full pricing breakdown.
              </div>
            </Card>
          ) : null}

          {running ? <Loading label="Calculating" /> : null}

          {result ? (
            <div className="stack" data-testid="result">
              <div className={verdict && !verdict.pass ? 'verdict fail' : 'verdict'}>
                <div>
                  <div className="verdict-title">
                    {verdict?.pass ? 'Pass · matches specification oracle' : 'Fail · deviation from oracle'}
                  </div>
                  <div className="small muted" style={{ marginTop: 4 }}>
                    {result.resolvedSchemeId} · {result.dayCountMethod}/{result.daysInYear} ·{' '}
                    {result.tierMethod.replace('_', ' ')} · {result.calcMode} ·{' '}
                    {result.elapsedDays} day(s)
                  </div>
                </div>
                <div className="btn-row">
                  {result.interestType === 'NCI' ? <Badge tone="warn">NCI</Badge> : null}
                  {result.exceptionCode ? <Badge tone="fail">{result.exceptionCode}</Badge> : null}
                  <span data-testid="verdict" style={{ display: 'none' }}>
                    {verdict?.pass ? 'PASS' : 'FAIL'}
                  </span>
                  <Badge tone={verdict?.pass ? 'pass' : 'fail'}>
                    {verdict?.pass ? 'PASS' : 'FAIL'}
                  </Badge>
                </div>
              </div>

              {result.exceptionCode ? (
                <div className="alert error">
                  <div className="alert-title">Routed out of the credit engine</div>
                  {result.exceptionCode} — stored accrual {stored5(result.dailyAccrualStored)}, applied rate{' '}
                  {pct(result.appliedRate)}.
                </div>
              ) : null}

              {result.warnings && result.warnings.length > 0 ? (
                <div className="alert">
                  <div className="alert-title">Audit warnings</div>
                  {result.warnings.join(' · ')}
                </div>
              ) : null}

              <Card title="Oracle checks" meta={`${verdict?.checks.length ?? 0} check(s)`} tight>
                {verdict && verdict.checks.length > 0 ? (
                  <div className="table-wrap">
                    <table className="data">
                      <thead>
                        <tr>
                          <th>Check</th>
                          <th>Expected</th>
                          <th>Actual</th>
                          <th>Result</th>
                        </tr>
                      </thead>
                      <tbody>
                        {verdict.checks.map((check) => (
                          <tr key={check.label}>
                            <td>{check.label}</td>
                            <td className="num">{check.expected}</td>
                            <td className="num">{check.actual}</td>
                            <td>
                              <Badge tone={check.ok ? 'pass' : 'fail'}>{check.ok ? 'ok' : 'diff'}</Badge>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                ) : (
                  <div className="card-body small muted">No oracle is published for this sub-case.</div>
                )}
              </Card>

              <Breakdown result={result} />

              <Card title="Presentment" meta={result.currency}>
                <div className="grid grid-3">
                  <div>
                    <div className="stat-label">Stored accrual</div>
                    <div className="stat-value" style={{ fontSize: 20 }}>
                      {stored5(result.dailyAccrualStored)}
                    </div>
                  </div>
                  <div>
                    <div className="stat-label">Display</div>
                    <div className="stat-value" style={{ fontSize: 20 }}>
                      {money(result.displayAmount)}
                    </div>
                  </div>
                  <div>
                    <div className="stat-label">Reconciliation</div>
                    <div style={{ marginTop: 12 }}>
                      <Badge tone={result.reconciliationStatus === 'BALANCED' ? 'pass' : 'fail'}>
                        {result.reconciliationStatus}
                      </Badge>
                    </div>
                  </div>
                </div>
              </Card>
            </div>
          ) : null}
        </div>
      </div>
    </>
  );
}
