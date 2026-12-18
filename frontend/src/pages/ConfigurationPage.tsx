import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Account, Fixing, Scheme, TierMatrixView } from '../api/types';
import { money, pct } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader } from '../components/ui';

function upperBand(value?: number) {
  return value === undefined || value === null ? '∞' : money(value);
}

export function ConfigurationPage() {
  const [schemes, setSchemes] = useState<Scheme[]>([]);
  const [schemeId, setSchemeId] = useState('SCH-HKD-STD-01');
  const [matrix, setMatrix] = useState<TierMatrixView | null>(null);
  const [fixings, setFixings] = useState<Fixing[]>([]);
  const [accounts, setAccounts] = useState<Account[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([api.schemes(), api.fixings(), api.accounts()])
      .then(([schemeList, fixingList, accountList]) => {
        setSchemes(schemeList);
        setFixings(fixingList);
        setAccounts(accountList);
      })
      .catch(setError)
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    if (!schemeId) {
      return;
    }
    api.tiers(schemeId).then(setMatrix).catch(setError);
  }, [schemeId]);

  const scheme = schemes.find((item) => item.schemeId === schemeId);

  return (
    <>
      <PageHeader
        index="05 / CONFIGURATION"
        title="Pricing configuration"
        kicker="Scheme definitions, two-dimensional tier matrices and market fixings. Matrices are validated at deployment: cent gaps, overlaps and floors above caps are rejected before any accrual can run."
      />

      {error ? <ErrorBanner error={error} /> : null}
      {loading ? <Loading label="Loading configuration" /> : null}

      {!loading ? (
        <div className="stack">
          <div className="split">
            <div className="stack">
              <Card title="Scheme" meta="definition" black>
                <div className="field">
                  <label htmlFor="scheme-pick">Scheme</label>
                  <select
                    id="scheme-pick"
                    data-testid="scheme-pick"
                    value={schemeId}
                    onChange={(event) => setSchemeId(event.target.value)}
                  >
                    {schemes.map((item) => (
                      <option key={item.schemeId} value={item.schemeId}>
                        {item.schemeId} · {item.schemeName}
                      </option>
                    ))}
                  </select>
                </div>

                {scheme ? (
                  <dl className="kv" style={{ marginTop: 16 }}>
                    <div>
                      <dt>Mode</dt>
                      <dd>{scheme.calcMode}</dd>
                    </div>
                    <div>
                      <dt>Tier method</dt>
                      <dd>{scheme.tierMethod.replace('_', ' ')}</dd>
                    </div>
                    <div>
                      <dt>Day option</dt>
                      <dd>{scheme.dayOption}</dd>
                    </div>
                    <div>
                      <dt>Base rate code</dt>
                      <dd>{scheme.baseRateCode}</dd>
                    </div>
                    <div>
                      <dt>Margin</dt>
                      <dd>{pct(scheme.marginPct)}</dd>
                    </div>
                    <div>
                      <dt>Floor / cap</dt>
                      <dd>
                        {pct(scheme.minRate)} / {pct(scheme.maxRate)}
                      </dd>
                    </div>
                    <div>
                      <dt>Fallback fixing</dt>
                      <dd>{scheme.fallbackRateCode ?? 'none'}</dd>
                    </div>
                    <div>
                      <dt>Cells</dt>
                      <dd>{matrix?.cells.length ?? '—'}</dd>
                    </div>
                  </dl>
                ) : null}
              </Card>

              <Card title="Deployment validation" meta={matrix?.validation.valid ? 'valid' : 'invalid'}>
                <div style={{ marginBottom: 12 }}>
                  <Badge tone={matrix?.validation.valid ? 'pass' : 'fail'}>
                    <span data-testid="validation-status">
                      {matrix?.validation.valid ? 'VALID' : 'INVALID'}
                    </span>
                  </Badge>
                </div>
                {matrix && matrix.validation.issues.length > 0 ? (
                  <ul className="small" style={{ margin: 0, paddingLeft: 18 }}>
                    {matrix.validation.issues.map((issue) => (
                      <li key={issue.code + issue.detail}>
                        <span className="mono">{issue.code}</span> — {issue.detail}
                      </li>
                    ))}
                  </ul>
                ) : (
                  <div className="small muted">
                    Bands are contiguous closed cent intervals, start at zero and end open-ended.
                  </div>
                )}
              </Card>
            </div>

            <Card title="Two-dimensional tier matrix" meta={`${matrix?.cells.length ?? 0} cells`} tight>
              {matrix && matrix.cells.length > 0 ? (
                <div className="table-wrap">
                  <table className="data" data-testid="tier-table">
                    <thead>
                      <tr>
                        <th>Tier</th>
                        <th>TRB band</th>
                        <th>Balance band</th>
                        <th>Source code</th>
                        <th className="num">Spread</th>
                        <th className="num">Variance</th>
                        <th className="num">Bonus</th>
                        <th className="num">Floor</th>
                      </tr>
                    </thead>
                    <tbody>
                      {matrix.cells.map((cell) => (
                        <tr key={cell.tierId}>
                          <td className="mono">T{cell.tierIndex}</td>
                          <td className="mono small">
                            {money(cell.trbLower)} – {upperBand(cell.trbUpper)}
                          </td>
                          <td className="mono small">
                            {money(cell.balLower)} – {upperBand(cell.balUpper)}
                          </td>
                          <td className="mono small">{cell.sourceRateCode ?? 'scheme base'}</td>
                          <td className="num">{pct(cell.baseSpread)}</td>
                          <td className="num">{pct(cell.pctVariance)}</td>
                          <td className="num">{pct(cell.bonusSpread)}</td>
                          <td className="num">{pct(cell.minRate)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <Empty>No tier cells.</Empty>
              )}
            </Card>
          </div>

          <div className="grid grid-2">
            <Card title="Market fixings" meta={`${fixings.length} row(s)`} tight>
              {fixings.length === 0 ? (
                <Empty>No fixings loaded.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="data" data-testid="fixing-table">
                    <thead>
                      <tr>
                        <th>Rate code</th>
                        <th>Fixing date</th>
                        <th>Tenor</th>
                        <th className="num">Applied</th>
                        <th>Status</th>
                      </tr>
                    </thead>
                    <tbody>
                      {fixings.slice(0, 40).map((fixing) => (
                        <tr key={`${fixing.rateCode}-${fixing.fixingDate}`}>
                          <td className="mono">{fixing.rateCode}</td>
                          <td className="mono small">{fixing.fixingDate}</td>
                          <td className="small">{fixing.tenor}</td>
                          <td className="num">{pct(fixing.appliedRate)}</td>
                          <td>
                            <Badge tone="neutral">{fixing.status}</Badge>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>

            <Card title="Account profiles" meta={`${accounts.length} account(s)`} tight>
              {accounts.length === 0 ? (
                <Empty>No account profiles.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="data">
                    <thead>
                      <tr>
                        <th>Account</th>
                        <th>Currency</th>
                        <th>Default scheme</th>
                        <th>Override</th>
                        <th>Flags</th>
                      </tr>
                    </thead>
                    <tbody>
                      {accounts.slice(0, 40).map((account) => (
                        <tr key={account.accountId}>
                          <td>{account.accountId}</td>
                          <td className="mono">{account.currency}</td>
                          <td className="mono small">{account.defaultSchemeId}</td>
                          <td className="mono small muted">
                            {account.schemeOverrideId
                              ? `${account.schemeOverrideId} → ${account.overrideToDate ?? 'open'}`
                              : '—'}
                          </td>
                          <td className="small">
                            {account.staffInd === 'Y' ? <Badge tone="red">STAFF</Badge> : null}{' '}
                            {account.nciExemptInd === 'Y' ? <Badge tone="warn">NCI EXEMPT</Badge> : null}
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
