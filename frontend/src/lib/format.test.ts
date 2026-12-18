import { describe, expect, it } from 'vitest';
import { compact, dayLabel, money, pct, pctShort, signedMoney, stored5, timeLabel } from './format';

describe('format.money', () => {
  it('renders two decimals with thousands separators', () => {
    expect(money(172.60273)).toBe('172.60');
    expect(money(1234567.891)).toBe('1,234,567.89');
  });

  it('renders an em dash for missing values', () => {
    expect(money(undefined)).toBe('—');
    expect(money(null)).toBe('—');
  });

  it('prefixes positive values in signedMoney only', () => {
    expect(signedMoney(20.54794)).toBe('+20.55');
    expect(signedMoney(-5)).toBe('-5.00');
    expect(signedMoney(0)).toBe('0.00');
  });
});

describe('format.stored5', () => {
  it('keeps five decimal places verbatim', () => {
    expect(stored5(172.60273)).toBe('172.60273');
    expect(stored5(0)).toBe('0.00000');
    expect(stored5(1120)).toBe('1120.00000');
  });
});

describe('format.pct', () => {
  it('scales a decimal fraction to a percentage', () => {
    expect(pct(0.07)).toBe('7.00000%');
    expect(pct(0.002)).toBe('0.20000%');
    expect(pctShort(0.07)).toBe('7.00%');
    expect(pct(undefined)).toBe('—');
  });
});

describe('format dates and compact numbers', () => {
  it('truncates ISO timestamps to the day', () => {
    expect(dayLabel('2026-03-09T00:00:00Z')).toBe('2026-03-09');
    expect(dayLabel(null)).toBe('—');
  });

  it('falls back to the raw string when a time label is unparsable', () => {
    expect(timeLabel(undefined)).toBe('—');
    expect(timeLabel('not-a-date')).toBe('not-a-date');
  });

  it('abbreviates large values', () => {
    expect(compact(1500)).toBe('1.5K');
    expect(compact(2_400_000)).toBe('2.4M');
  });
});
