import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { AuditEvent } from '../api/types';
import { timeLabel } from '../lib/format';
import { Badge, Card, Empty, ErrorBanner, Loading, PageHeader } from '../components/ui';

export function AuditPage() {
  const [events, setEvents] = useState<AuditEvent[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  function load() {
    setLoading(true);
    api.audit(100)
      .then(setEvents)
      .catch(setError)
      .finally(() => setLoading(false));
  }

  useEffect(load, []);

  return (
    <>
      <PageHeader
        index="06 / AUDIT"
        title="Audit trail"
        kicker="Every calculation run, adjustment, suppressed duplicate and capitalisation is recorded with the operator, entity and detail. History is append-only."
        actions={
          <button className="btn btn-ghost" onClick={load}>
            Refresh
          </button>
        }
      />

      {error ? <ErrorBanner error={error} /> : null}
      {loading ? <Loading label="Loading audit trail" /> : null}

      <Card title="Events" meta={`${events.length} shown`} tight>
        {events.length === 0 && !loading ? (
          <Empty>No audit events recorded.</Empty>
        ) : (
          <div className="table-wrap">
            <table className="data" data-testid="audit-table">
              <thead>
                <tr>
                  <th>Occurred</th>
                  <th>Operator</th>
                  <th>Action</th>
                  <th>Entity</th>
                  <th>Detail</th>
                </tr>
              </thead>
              <tbody>
                {events.map((event) => (
                  <tr key={event.eventId}>
                    <td className="mono small nowrap">{timeLabel(event.occurredAt)}</td>
                    <td>{event.operator}</td>
                    <td>
                      <Badge tone="neutral">{event.action}</Badge>
                    </td>
                    <td className="small muted">
                      {event.entityType} · <span className="mono">{event.entityId.slice(0, 8)}</span>
                    </td>
                    <td className="small">{event.detail}</td>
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
