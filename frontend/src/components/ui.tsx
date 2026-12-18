import type { ReactNode } from 'react';
import { ApiError } from '../api/client';

export function PageHeader({
  index,
  title,
  kicker,
  actions
}: {
  index: string;
  title: string;
  kicker?: string;
  actions?: ReactNode;
}) {
  return (
    <div className="page-header">
      <div>
        <div className="page-index">{index}</div>
        <h1 className="page-title">{title}</h1>
        {kicker ? <p className="page-kicker">{kicker}</p> : null}
      </div>
      {actions ? <div className="page-actions">{actions}</div> : null}
    </div>
  );
}

export function Card({
  title,
  meta,
  black = false,
  tight = false,
  foot,
  children
}: {
  title: string;
  meta?: ReactNode;
  black?: boolean;
  tight?: boolean;
  foot?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section className="card">
      <div className={black ? 'card-head black' : 'card-head'}>
        <span className="card-title">{title}</span>
        {meta ? <span className="card-meta">{meta}</span> : null}
      </div>
      <div className={tight ? 'card-body tight' : 'card-body'}>{children}</div>
      {foot ? <div className="card-foot">{foot}</div> : null}
    </section>
  );
}

export function Stat({
  label,
  value,
  note,
  accent = false
}: {
  label: string;
  value: ReactNode;
  note?: string;
  accent?: boolean;
}) {
  return (
    <div className={accent ? 'stat accent' : 'stat'}>
      <div className="stat-label">{label}</div>
      <div className="stat-value">{value}</div>
      {note ? <div className="stat-note">{note}</div> : null}
    </div>
  );
}

export function Badge({
  tone = 'neutral',
  children
}: {
  tone?: 'neutral' | 'pass' | 'fail' | 'warn' | 'red' | 'dark';
  children: ReactNode;
}) {
  return <span className={`badge badge-${tone}`}>{children}</span>;
}

export function Loading({ label = 'Loading' }: { label?: string }) {
  return <div className="loading">{label}…</div>;
}

export function ErrorBanner({ error }: { error: unknown }) {
  const message = error instanceof Error ? error.message : String(error);
  const code = error instanceof ApiError ? error.code : 'REQUEST_FAILED';
  return (
    <div className="alert error" role="alert">
      <div className="alert-title">{code}</div>
      {message}
    </div>
  );
}

export function Empty({ children }: { children: ReactNode }) {
  return <div className="empty">{children}</div>;
}

export function KeyValue({ rows }: { rows: [string, ReactNode][] }) {
  return (
    <dl className="kv">
      {rows.map(([key, value]) => (
        <div key={key}>
          <dt>{key}</dt>
          <dd>{value}</dd>
        </div>
      ))}
    </dl>
  );
}
