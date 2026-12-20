export type LeakStatus = 'NEW' | 'VERIFIED' | 'RESOLVED' | 'FALSE_POSITIVE';
export type RiskLevel = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW';

export interface Leak {
  id: string;
  buildingId: number;
  measurementId?: string;
  maintenanceRequestId?: number;
  detectedAt: string;
  isSimulated?: boolean;
  method?: string;
  measuredValue?: number;
  expectedValue?: number;
  estimatedLossM3Day?: number;
  riskLevel: RiskLevel;
  status: LeakStatus;
}
