import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Posting } from '../api/types';
import { money } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader, Stat } from '../components/ui';

export function PostingsPage() {
  const [postings, setPostings] = useState<Posting[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  function load() {
    setLoading(true);
    api.postings()
      .then(setPostings)
      .catch(setError)
      .finally(() => setLoading(false));
  }

  useEffect(load, []);

  const total = postings.reduce((sum, posting) => sum + posting.totalInterest, 0);
  const capitalizations = postings.filter((posting) => posting.postingType === 'CAPITALIZE').length;
  const fees = postings.filter((posting) => posting.postingType === 'NCI_CHARGE').length;

  return (
    <>
      <PageHeader
        index="04 / POSTINGS"
        title="Posting instructions"
        kicker="Immutable, idempotent payout instructions. Each capitalisation instruction carries a deterministic key so a repeated period close cannot create a second movement."
        actions={
          <button className="btn btn-ghost" onClick={load}>
            Refresh
          </button>
        }
      />

      {error ? <ErrorBanner error={error} /> : null}

      <div className="grid grid-4" style={{ marginBottom: 20 }}>
        <Stat label="Instructions" value={postings.length} note="total issued" accent />
        <Stat label="Capitalisations" value={capitalizations} note="period payouts" />
        <Stat label="NCI charges" value={fees} note="separate fee stream" />
        <Stat label="Total payed out" value={money(total)} note="sum of instruction totals" />
      </div>

      {loading ? <Loading label="Loading postings" /> : null}

      <Card title="Instruction ledger" meta="newest first" tight>
        {postings.length === 0 && !loading ? (
          <Empty>No posting instructions. Capitalise a period from the accrual ledger.</Empty>
        ) : (
          <div className="table-wrap">
            <table className="data" data-testid="posting-table">
              <thead>
                <tr>
                  <th>Instruction</th>
                  <th>Account</th>
                  <th>Period</th>
                  <th className="num">Total interest</th>
                  <th>Type</th>
                  <th>Status</th>
                  <th>Idempotency key</th>
                </tr>
              </thead>
              <tbody>
                {postings.map((posting) => (
                  <tr key={posting.instructionId}>
                    <td className="mono small">{posting.instructionId.slice(0, 8)}</td>
                    <td>{posting.accountId}</td>
                    <td className="mono small">
                      {posting.periodStart} → {posting.periodEnd}
                    </td>
                    <td className="num">{money(posting.totalInterest)}</td>
                    <td>
                      <Badge tone={posting.postingType === 'NCI_CHARGE' ? 'warn' : 'neutral'}>
                        {posting.postingType}
                      </Badge>
                    </td>
                    <td>
                      <Badge tone={posting.status === 'POSTED' ? 'pass' : 'neutral'}>{posting.status}</Badge>
                    </td>
                    <td className="mono small muted">{posting.idempotencyKey.slice(0, 16)}…</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </>
  );
}
