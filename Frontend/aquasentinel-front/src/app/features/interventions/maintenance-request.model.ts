export type MaintenancePriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type MaintenanceStatus = 'OPEN' | 'ASSIGNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface Assignment {
  id: string | number;
  technicianId: string | number;
  assignedAt?: string;
  unassignedAt?: string | null;
  reason?: string | null;
}

export interface HistoryEntry {
  id: string | number;
  oldStatus?: MaintenanceStatus | null;
  newStatus: MaintenanceStatus;
  changedAt: string;
  description?: string | null;
}

export interface MaintenanceRequest {
  id: string | number;
  buildingId: number;
  leakDetectionId?: string | number | null;
  priority: MaintenancePriority;
  status: MaintenanceStatus;
  scheduledDate: string;
  completedAt?: string | null;
  estimatedLossM3Day?: number | null;
  laborCost?: number | null;
  partsCost?: number | null;
  assignments: Assignment[];
  history: HistoryEntry[];
}

export interface CreateMaintenanceRequest {
  buildingId: number;
  priority: MaintenancePriority;
  scheduledDate: string;
}
