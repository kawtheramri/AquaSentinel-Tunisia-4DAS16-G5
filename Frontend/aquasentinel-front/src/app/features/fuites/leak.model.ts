export type LeakStatus = 'NEW' | 'VERIFIED' | 'RESOLVED' | 'FALSE_POSITIVE';
export type RiskLevel = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW';
export type DetectionMethod = 'NIGHT_FLOW' | 'CONTINUOUS_FLOW' | 'SUDDEN_PEAK';
export const DETECTION_METHODS: DetectionMethod[] = ['NIGHT_FLOW', 'CONTINUOUS_FLOW', 'SUDDEN_PEAK'];

export interface Leak {
  id: string;
  buildingId: number;
  measurementId?: string;
  maintenanceRequestId?: number;
  detectedAt: string;
  isSimulated?: boolean;
  method?: DetectionMethod;
  measuredValue?: number;
  expectedValue?: number;
  estimatedLossM3Day?: number;
  riskLevel: RiskLevel;
  status: LeakStatus;
}

/** Corps de POST et PUT /api/leaks : le backend calcule la perte, le risque et le statut. */
export interface LeakInput {
  buildingId: number;
  measurementId?: string;
  method: DetectionMethod;
  measuredValue: number;
  expectedValue: number;
  isSimulated?: boolean;
}

export interface LeakHistory {
  id: string;
  oldStatus: LeakStatus | null;
  newStatus: LeakStatus;
  changedAt: string;
  reason: string | null;
}

export interface PriorityEntry {
  buildingId: number;
  name: string;
  type: string;
  city: string;
  estimatedBaselineM3Day: number | null;
  openLeaks: number;
  lossM3Day: number;
  lossPct: number | null;
  priority: string;
}
export interface Priorities { status: string; ranking: PriorityEntry[]; }

/** État de chaque service appelé : OK, INDISPONIBLE, INTROUVABLE ou NON_APPELE. */
export type Sources = Record<string, string>;

export interface Diagnostic {
  buildingId: number;
  buildingName: string | null;
  verdict: string;
  recommendation: string;
  openLeaks: number;
  lossM3Day: number;
  lossPctOfBaseline: number | null;
  driftVerdict: string;
  driftVariationPct: number | null;
  activeInterventions: number;
  overdueLeaks: number;
  sources: Sources;
}

export interface Drift {
  buildingId: number;
  verdict: string;
  recentDailyM3: number | null;
  previousDailyM3: number | null;
  variationPct: number | null;
  openLeak: boolean;
  recommendation: string;
}

export interface RepairOrReplace {
  buildingId: number;
  decision: string;
  argument: string;
  leaksLast12Months: number;
  averageIntervalDays: number | null;
  intervalTrend: string;
  waterLostM3: number;
  waterCostTnd: number;
  interventions: number;
  costSoFarTnd: number;
  projectedNext12MonthsTnd: number;
  replacementCostTnd: number | null;
  paybackMonths: number | null;
  sources: Sources;
}

export interface DetectionRule {
  id: string;
  method: DetectionMethod;
  buildingType: string;
  thresholdPct: number;
  nightStart: string | null;
  nightEnd: string | null;
  minDurationHours: number | null;
  active: boolean;
}
export type DetectionRuleInput = Omit<DetectionRule, 'id'>;
