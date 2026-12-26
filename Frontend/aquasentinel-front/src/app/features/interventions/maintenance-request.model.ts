export type MaintenancePriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type MaintenanceStatus = 'OPEN' | 'ASSIGNED' | 'IN_PROGRESS' | 'WAITING_PART' | 'COMPLETED' | 'CANCELLED';
export type ReservationStatus = 'PENDING' | 'RESERVED' | 'CONSUMED' | 'RELEASED';

export interface Assignment {
  id: number;
  technicianId: number;
  technicianName: string | null;
  assignedAt: string | null;
  unassignedAt: string | null;
  reason: string | null;
}

export interface PartUsage {
  id: number;
  maintenanceRequestId: number;
  partReference: string;
  quantity: number;
  unitPrice: number | null;
  reservationStatus: ReservationStatus | null;
  reservationId: number | null;
}

export interface HistoryEntry {
  id: number;
  oldStatus: MaintenanceStatus | null;
  newStatus: MaintenanceStatus;
  changedAt: string;
  changedBy: number | null;
  description: string | null;
}

export interface InterventionReport {
  id: number;
  summary: string | null;
  workDone: string | null;
  durationHours: number | null;
  writtenAt: string | null;
  writtenBy: number | null;
}

export interface MaintenanceRequest {
  id: number;
  buildingId: number;
  leakDetectionId: string | null;
  priority: MaintenancePriority;
  status: MaintenanceStatus;
  scheduledDate: string | null;
  completedAt: string | null;
  estimatedLossM3Day: number | null;
  laborCost: number | null;
  partsCost: number | null;
  toReassign: boolean;
  escalated: boolean;
  assignments: Assignment[];
  parts: PartUsage[];
  history: HistoryEntry[];
  report: InterventionReport | null;
}

export interface CreateMaintenanceRequest {
  buildingId: number;
  leakDetectionId?: string | null;
  priority: MaintenancePriority;
  scheduledDate?: string | null;
  estimatedLossM3Day?: number | null;
}

export interface UpdateMaintenanceRequest extends CreateMaintenanceRequest {}

export interface AssignmentResult {
  requestId: number;
  technicianId: number;
  technicianName: string;
  status: string;
}

export interface ReservationResult {
  requestId: number;
  status: string;
  partsCost: number;
}

export interface CompleteInterventionDTO {
  result: 'SUCCESS' | 'FAILED';
  actualDurationHours: number;
  notes: string | null;
  laborCost: number | null;
}

export interface EstimateRequest {
  parts?: Array<{ partReference: string; quantity: number }>;
  estimatedHours?: number | null;
}

export interface EstimateWarning {
  code: string;
  message: string;
  partReference: string | null;
  substitutions: string[];
}

export interface EstimateResponse {
  laborCost: number;
  partsCost: number;
  urgencySurcharge: number;
  total: number;
  earliestStartDate: string | null;
  slaBreached: boolean;
  warnings: EstimateWarning[];
}
