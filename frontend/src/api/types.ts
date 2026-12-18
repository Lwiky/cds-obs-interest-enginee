export interface CalcRequest {
  accountId: string;
  currency: string;
  calculationDate: string;
  nextProcessingDate: string;
  dayEndLedgerBalance: number;
  totalRelationshipBalance: number;
  openingAccruedInterest: number;
  staff: boolean;
  nciExemption: boolean;
  schemeCode: string;
  overdraftEligible: boolean;
  schedule?: Record<string, string>;
}

export interface ResolutionStep {
  rule: string;
  candidate: string;
  applied: boolean;
  reason: string;
}

export interface Resolution {
  winner: string;
  chain: ResolutionStep[];
}

export interface Pricing {
  sourceRateCode: string;
  sourceRate: number;
  marginPct: number;
  marginAdditive: number;
  baseRate: number;
  variancePct: number;
  tierSpread: number;
  bonusSpread: number;
  derivedRate: number;
  floorRate?: number;
  capRate?: number;
  appliedRate: number;
  clamped: boolean;
  fallbackApplied: boolean;
}

export interface Slice {
  index: number;
  lower: number;
  upper?: number;
  rate: number;
  sliceBalance: number;
  amount: number;
}

export interface FactorInfo {
  dayOption: string;
  denominator: number;
  elapsedDays: number;
  dailyFactor: string;
  compoundFactor?: string;
  openingAccrualBasis: number;
}

export interface Segment {
  from: string;
  to: string;
  days: number;
  appliedRate: number;
  amount: number;
}

export interface Amounts {
  raw: string;
  stored: number;
  display: number;
}

export interface Breakdown {
  resolution: Resolution;
  pricing: Pricing;
  tierSlices: Slice[];
  factor: FactorInfo;
  segments: Segment[];
  amounts: Amounts;
}

export interface LocatedTier {
  tierIndex: number;
  lower: number;
  upper?: number;
  rate: number;
}

export interface CalculationResult {
  accountId: string;
  currency: string;
  calculationDate: string;
  resolvedSchemeId: string;
  dayCountMethod: string;
  daysInYear: number;
  elapsedDays: number;
  tierMethod: string;
  calcMode: string;
  appliedRate: number;
  locatedTier?: LocatedTier;
  dailyRateFactor: string;
  rawCalculatedAmount: string;
  dailyAccrualStored: number;
  displayAmount: number;
  interestType: 'CREDIT' | 'NCI';
  nciFee?: number;
  reconciliationStatus: string;
  exceptionCode?: string;
  warnings?: string[];
  breakdown: Breakdown;
}

export interface Expectation {
  stored?: number;
  display?: number;
  dailyFactor?: string;
  appliedRate?: number;
  interestType?: string;
  nciFee?: number;
  exceptionCode?: string;
  ruleAssertion?: string;
}

export interface OpsSpec {
  valueDate?: string;
  postingDate?: string;
  deltaBalance?: number;
  reasonCode?: string;
  opening?: number;
  accruals?: number;
  adjustments?: number;
  capitalized?: number;
  expectedDelta?: number;
  expectedClosing?: number;
  replayedDays?: number;
}

export type ScenarioKind = 'CALCULATION' | 'ADJUSTMENT' | 'CAPITALIZATION';

export interface ScenarioCase {
  label: string;
  kind: ScenarioKind;
  request?: CalcRequest;
  schedule?: Record<string, string>;
  expected?: Expectation;
  ops?: OpsSpec;
}

export interface Scenario {
  id: string;
  title: string;
  category: string;
  requirement: string;
  description: string;
  uiPage: string;
  cases: ScenarioCase[];
}

export interface Proof {
  opening: number;
  accruals: number;
  adjustments: number;
  capitalized: number;
  closing: number;
  residual: number;
  status: 'BALANCED' | 'ALARM';
  tolerance: number;
}

export interface Accrual {
  accrualId: string;
  accountId: string;
  accrualDate: string;
  dayEndBalance: number;
  appliedRate: number;
  dailyFactor: string;
  accruedAmount: number;
  interestType: string;
  status: string;
  schemeId?: string;
  currency?: string;
}

export interface Adjustment {
  adjustmentId: string;
  accountId: string;
  valueDate: string;
  postingDate: string;
  originalAccrual: number;
  revisedAccrual: number;
  deltaAmount: number;
  idempotencyKey: string;
  reasonCode: string;
}

export interface Posting {
  instructionId: string;
  accountId: string;
  periodStart: string;
  periodEnd: string;
  totalInterest: number;
  postingType: string;
  idempotencyKey: string;
  status: string;
}

export interface LedgerView {
  accountId: string;
  currency?: string;
  position: number;
  openingPosition: number;
  accruals: Accrual[];
  adjustments: Adjustment[];
  postings: Posting[];
  reconciliation: Proof;
}

export interface Scheme {
  schemeId: string;
  schemeName: string;
  calcMode: string;
  tierMethod: string;
  dayOption: string;
  baseRateCode: string;
  marginPct: number;
  marginAdditive: number;
  minRate?: number;
  maxRate?: number;
  fallbackRateCode?: string;
}

export interface TierCell {
  tierId: string;
  schemeId: string;
  tierIndex: number;
  trbLower: number;
  trbUpper?: number;
  balLower: number;
  balUpper?: number;
  sourceRateCode?: string;
  baseSpread: number;
  pctVariance: number;
  bonusSpread: number;
  minRate?: number;
  maxRate?: number;
}

export interface ValidationIssue {
  code: string;
  detail: string;
}

export interface TierMatrixView {
  schemeId: string;
  cells: TierCell[];
  validation: { valid: boolean; issues: ValidationIssue[] };
}

export interface Fixing {
  rateCode: string;
  fixingDate: string;
  tenor: string;
  bidRate: number;
  offerRate: number;
  appliedRate: number;
  status: string;
  fallbackRateCode?: string;
}

export interface Account {
  accountId: string;
  currency: string;
  productCode?: string;
  customerGroup?: string;
  staffInd: string;
  nciExemptInd: string;
  schemeOverrideId?: string;
  overrideFromDate?: string;
  overrideToDate?: string;
  segmentSchemeId?: string;
  defaultSchemeId?: string;
}

export interface AuditEvent {
  eventId: string;
  occurredAt: string;
  operator: string;
  action: string;
  entityType: string;
  entityId: string;
  detail: string;
}

export interface Dashboard {
  accountsProcessed: number;
  totalCreditAccrued: number;
  totalNciCharged: number;
  postingsIssued: number;
  reconciliationAlarms: number;
  trend: { date: string; credit: number; nci: number }[];
  recentActivity: AuditEvent[];
}

export interface AdjustmentResponse {
  adjustment: Adjustment;
  duplicateSuppressed: boolean;
  replayedDays: number;
  message: string;
}

export interface CapitalizationResponse {
  instruction: Posting;
  openingPosition: number;
  accruedInPeriod: number;
  adjustmentsInPeriod: number;
  capitalizedAmount: number;
  closingPosition: number;
  duplicateSuppressed: boolean;
  reconciliation: Proof;
}
