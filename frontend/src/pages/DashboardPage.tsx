import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Dashboard } from '../api/types';
import { compact, money, timeLabel } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader, Stat } from '../components/ui';

export function DashboardPage() {
  const [data, setData] = useState<Dashboard | null>(null);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    api.dashboard().then(setData).catch(setError);
  }, []);

  const maxCredit = Math.max(1, ...(data?.trend ?? []).map((point) => Math.abs(point.credit)));

  return (
    <>
      <PageHeader
        index="00 / PORTFOLIO"
        title="Operations dashboard"
        kicker="Daily accrual posture across the deposit book: credit accrued, negative credit interest charged, posting instructions issued and reconciliation exceptions."
      />

      {error ? <ErrorBanner error={error} /> : null}
      {!data && !error ? <Loading label="Loading portfolio" /> : null}

      {data ? (
        <div className="stack">
          <div className="grid grid-5">
            <Stat label="Accounts processed" value={data.accountsProcessed.toLocaleString()} note="distinct accounts with accruals" />
            <Stat label="Credit accrued" value={money(data.totalCreditAccrued)} note="stored at 5 dp" accent />
            <Stat label="NCI charged" value={money(data.totalNciCharged)} note="absolute customer fee" />
            <Stat label="Postings issued" value={data.postingsIssued.toLocaleString()} note="capitalisation instructions" />
            <Stat
              label="Reconciliation alarms"
              value={data.reconciliationAlarms.toLocaleString()}
              note={data.reconciliationAlarms === 0 ? 'all proofs balanced' : 'review required'}
            />
          </div>

          <div className="grid grid-2">
            <Card title="Accrual trend" meta="by business date" foot={`${data.trend.length} business date(s) with activity`}>
              {data.trend.length === 0 ? (
                <Empty>No accruals yet. Run an end-of-day calculation to populate the trend.</Empty>
              ) : (
                <div className="trend-wrap">
                  <div className="trend" data-testid="trend">
                    {data.trend.map((point) => (
                      <div
                        key={point.date}
                        className="trend-bar"
                        style={{ height: `${Math.max(4, (Math.abs(point.credit) / maxCredit) * 100)}%` }}
                        title={`${point.date}: ${money(point.credit)} · NCI ${money(point.nci)}`}
                      >
                        <span>{point.date.slice(5)}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </Card>

            <Card title="Latest activity" meta="audit trail" tight>
              {data.recentActivity.length === 0 ? (
                <Empty>No operator activity recorded.</Empty>
              ) : (
                <div className="table-wrap">
                  <table className="data">
                    <thead>
                      <tr>
                        <th>Time</th>
                        <th>Operator</th>
                        <th>Action</th>
                        <th>Entity</th>
                      </tr>
                    </thead>
                    <tbody>
                      {data.recentActivity.map((event) => (
                        <tr key={event.eventId}>
                          <td className="mono small nowrap">{timeLabel(event.occurredAt)}</td>
                          <td>{event.operator}</td>
                          <td>
                            <Badge tone="neutral">{event.action}</Badge>
                          </td>
                          <td className="small muted">
                            {event.entityType} · {event.entityId.slice(0, 8)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Card>
          </div>

          <div className="grid grid-3">
            <Card title="Engine contract" meta="specification">
              <dl className="kv">
                <div>
                  <dt>Scenarios</dt>
                  <dd>26</dd>
                </div>
                <div>
                  <dt>Requirements</dt>
                  <dd>FR-01…FR-11</dd>
                </div>
                <div>
                  <dt>Precision</dt>
                  <dd>14 / 5 / 2</dd>
                </div>
                <div>
                  <dt>Day options</dt>
                  <dd>A · B · C · E</dd>
                </div>
              </dl>
            </Card>
            <Card title="Volume" meta="stored ledger">
              <dl className="kv">
                <div>
                  <dt>Credit total</dt>
                  <dd>{compact(data.totalCreditAccrued)}</dd>
                </div>
                <div>
                  <dt>NCI total</dt>
                  <dd>{compact(data.totalNciCharged)}</dd>
                </div>
                <div>
                  <dt>Postings</dt>
                  <dd>{data.postingsIssued}</dd>
                </div>
                <div>
                  <dt>Alarms</dt>
                  <dd>{data.reconciliationAlarms}</dd>
                </div>
              </dl>
            </Card>
            <Card title="Next actions" meta="runbook">
              <div className="small muted" style={{ lineHeight: 1.7 }}>
                1. Load a golden scenario in the Calculation Studio.
                <br />
                2. Post an end-of-day accrual to the ledger.
                <br />
                3. Submit a backdated adjustment and replay it to prove idempotency.
                <br />
                4. Capitalize the period and confirm the roll-forward proof.
              </div>
            </Card>
          </div>
        </div>
      ) : null}
    </>
  );
}
