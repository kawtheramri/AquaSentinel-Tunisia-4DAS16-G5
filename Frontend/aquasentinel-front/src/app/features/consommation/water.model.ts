export type MeasureSource = 'METER' | 'SIMULATOR' | 'MANUAL' | 'CSV';
export type MeasureStatus = 'VALID' | 'CORRECTED' | 'INVALID';
export type PeriodType = 'DAY' | 'WEEK' | 'MONTH';
export const SOURCES: MeasureSource[] = ['METER', 'SIMULATOR', 'MANUAL', 'CSV'];

export interface Measurement {
  id: number;
  buildingId: number;
  meterRef: string;
  indexM3: number;
  consumptionM3: number | null;
  measuredAt: string;
  source: MeasureSource;
  status: MeasureStatus;
  recordedBy?: number | null;
}

/** Corps de POST et PUT /api/measurements : le backend calcule la consommation et le statut. */
export interface MeasurementInput {
  buildingId: number;
  meterRef: string;
  indexM3: number;
  measuredAt: string;
  source: MeasureSource;
  recordedBy?: number | null;
}

export interface LastIndex {
  meterRef: string;
  indexM3: number;
  measuredAt: string;
}

export interface Correction {
  id: number;
  oldIndexM3: number;
  newIndexM3: number;
  reason: string;
  correctedAt: string;
}

export interface Summary {
  id: number;
  buildingId: number;
  periodType: PeriodType;
  periodStart: string;
  periodEnd: string;
  totalM3: number;
  measurementCount: number;
  variationPct: number | null;
  computedAt: string;
}

/** S2 : part des fuites dans un bilan. */
export interface LeakShare {
  summaryId: number;
  totalM3: number;
  leakM3: number;
  netM3: number;
  leakPct: number;
  openLeaks: number;
  repairedLeaks: number;
}

/** M1 : facture estimée du mois. */
export interface BillEstimate {
  buildingId: number;
  buildingCode: string;
  month: string;
  category: string;
  consumedM3: number;
  measuredDays: number;
  projectedM3: number;
  waterAmount: number;
  fixedFee: number;
  taxAmount: number;
  totalAmount: number;
}

/** M2 : compteurs actifs sans relevé. */
export interface SilentMeter {
  buildingId: number;
  buildingCode: string;
  meterRef: string;
  lastReadingAt: string | null;
  silentDays: number;
  verdict: string;
}
export interface SilentMeters { days: number; maintenanceDisponible: boolean; meters: SilentMeter[]; }

/** A1, A2, A3 : événements RabbitMQ envoyés et reçus. */
export interface SentEvent {
  id: number;
  routingKey: string;
  payload: string;
  status: 'PENDING' | 'SENT' | 'FAILED';
  attempts: number;
  createdAt: string;
  sentAt: string | null;
}
export interface ReceivedEvent {
  eventId: string;
  eventType: string;
  processedAt: string;
}
export interface RepairedLeak {
  leakId: string;
  buildingId: number;
  lossM3Day: number;
  startedAt: string;
  resolvedAt: string;
}
export interface WaterEvents { sent: SentEvent[]; received: ReceivedEvent[]; repairedLeaks: RepairedLeak[]; }
