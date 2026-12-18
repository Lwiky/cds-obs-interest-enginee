export function money(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return new Intl.NumberFormat('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  }).format(value);
}

export function signedMoney(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  const formatted = money(value);
  return value > 0 ? `+${formatted}` : formatted;
}

export function stored5(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return value.toFixed(5);
}

export function pct(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return `${(value * 100).toFixed(5)}%`;
}

export function pctShort(value?: number | null): string {
  if (value === null || value === undefined) {
    return '—';
  }
  return `${(value * 100).toFixed(2)}%`;
}

export function dayLabel(iso?: string | null): string {
  return iso ? iso.slice(0, 10) : '—';
}

export function timeLabel(iso?: string | null): string {
  if (!iso) {
    return '—';
  }
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? iso : date.toLocaleString('en-GB', { hour12: false });
}

export function compact(value: number): string {
  return new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 }).format(value);
}
