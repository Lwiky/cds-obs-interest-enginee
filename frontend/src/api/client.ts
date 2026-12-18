import type {
  Account, Adjustment, AdjustmentResponse, AuditEvent, CalculationResult, CalcRequest,
  CapitalizationResponse, Dashboard, Fixing, LedgerView, Posting, Proof, Scenario, Scheme,
  TierMatrixView
} from './types';

const BASE = (import.meta.env.VITE_API_BASE as string | undefined) ?? 'http://localhost:8091';

export class ApiError extends Error {
  status: number;
  code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {})
    }
  });

  if (!response.ok) {
    let code = 'HTTP_' + response.status;
    let detail = response.statusText;
    try {
      const problem = await response.json();
      code = problem.code ?? code;
      detail = problem.detail ?? problem.message ?? detail;
    } catch {
      // non-JSON error body
    }
    throw new ApiError(response.status, code, detail);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const api = {
  base: BASE,

  scenarios: () => request<{ count: number; scenarios: Scenario[] }>('/api/v1/scenarios'),

  calculate: (body: CalcRequest) =>
    request<CalculationResult>('/api/v1/interest/calculate', {
      method: 'POST',
      body: JSON.stringify(body)
    }),

  eod: (body: CalcRequest) =>
    request<{ calculation: CalculationResult; accrualId: string; persistedStoredAmount: number; reconciliation: Proof }>(
      '/api/v1/interest/eod',
      { method: 'POST', body: JSON.stringify(body) }
    ),

  ledger: (accountId: string) => request<LedgerView>(`/api/v1/ledger/${encodeURIComponent(accountId)}`),

  adjustments: (accountId?: string) =>
    request<Adjustment[]>(`/api/v1/adjustments${accountId ? `?accountId=${encodeURIComponent(accountId)}` : ''}`),

  postAdjustment: (body: {
    accountId: string;
    valueDate: string;
    postingDate?: string;
    deltaBalance: number;
    reasonCode: string;
    idempotencyKey?: string;
    schemeCode?: string;
  }) =>
    request<AdjustmentResponse>('/api/v1/adjustments', {
      method: 'POST',
      body: JSON.stringify(body)
    }),

  postings: (accountId?: string) =>
    request<Posting[]>(`/api/v1/postings${accountId ? `?accountId=${encodeURIComponent(accountId)}` : ''}`),

  capitalize: (body: { accountId: string; periodStart: string; periodEnd: string; postingDate?: string }) =>
    request<CapitalizationResponse>('/api/v1/postings/capitalize', {
      method: 'POST',
      body: JSON.stringify(body)
    }),

  schemes: () => request<Scheme[]>('/api/v1/schemes'),

  tiers: (schemeId: string) => request<TierMatrixView>(`/api/v1/schemes/${encodeURIComponent(schemeId)}/tiers`),

  fixings: () => request<Fixing[]>('/api/v1/fixings'),

  accounts: () => request<Account[]>('/api/v1/accounts'),

  profile: (accountId: string) => request<Account>(`/api/v1/profiles/${encodeURIComponent(accountId)}`),

  dashboard: () => request<Dashboard>('/api/v1/dashboard/summary'),

  audit: (limit = 60) => request<AuditEvent[]>(`/api/v1/audit?limit=${limit}`)
};
