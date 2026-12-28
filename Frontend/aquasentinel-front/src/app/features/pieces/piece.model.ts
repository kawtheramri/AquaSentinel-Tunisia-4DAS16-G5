export type PartStatus = 'AVAILABLE' | 'LOW_STOCK' | 'OUT_OF_STOCK';
export type ReservationStatus = 'HOLD' | 'RESERVED' | 'CONSUMED' | 'RELEASED' | 'EXPIRED';
export type MovementType = 'ENTRY' | 'RESERVE' | 'RELEASE' | 'EXIT';

export const PART_STATUSES: PartStatus[] = ['AVAILABLE', 'LOW_STOCK', 'OUT_OF_STOCK'];
export const RESERVATION_STATUSES: ReservationStatus[] = ['HOLD', 'RESERVED', 'CONSUMED', 'RELEASED', 'EXPIRED'];

export interface PartCategory {
  id: number;
  name: string;
  description: string | null;
}

export type PartCategoryInput = Omit<PartCategory, 'id'>;

export interface Supplier {
  id: number;
  name: string;
  phone: string | null;
  email: string | null;
  leadTimeDays: number | null;
}

export type SupplierInput = Omit<Supplier, 'id'>;

export interface SparePart {
  id: number;
  reference: string;
  name: string;
  description: string | null;
  unit: string | null;
  quantityInStock: number;
  reservedQuantity: number;
  minThreshold: number;
  maxCapacity: number | null;
  unitPrice: number;
  status: PartStatus;
  storageLocation: string | null;
  lastRestockedAt: string | null;
  createdAt: string;
  category: PartCategory | null;
  supplier: Supplier | null;
  availableQuantity: number;
  stockValue: number;
}

/** Corps de POST /api/parts et PUT /api/parts/{id}. */
export interface SparePartInput {
  reference: string;
  name: string;
  description?: string | null;
  unit?: string | null;
  quantityInStock: number;
  minThreshold: number;
  maxCapacity?: number | null;
  unitPrice: number;
  storageLocation?: string | null;
  categoryId?: number | null;
  supplierId?: number | null;
}

export interface StockAdjustmentRequest {
  delta: number;
  reference?: string | null;
}

export interface StockReservationRequest {
  partReference: string;
  quantity: number;
  maintenanceRequestId: number;
}

export interface MaintenanceActionRequest {
  partReference: string;
  maintenanceRequestId: number;
}

export interface Reservation {
  id: number;
  maintenanceRequestId: number | null;
  quantity: number;
  status: ReservationStatus;
  reservedAt: string;
  confirmedAt: string | null;
  expiresAt: string | null;
  source: string | null;
  sourceEventId: string | null;
  note: string | null;
  sparePart: SparePart;
}

export interface StockMovement {
  id: number;
  type: MovementType;
  quantity: number;
  movementDate: string;
  reference: string | null;
  sparePart: SparePart;
}

export interface RestockSuggestion {
  partId: number;
  reference: string;
  name: string;
  status: PartStatus;
  quantityInStock: number;
  reservedQuantity: number;
  availableQuantity: number;
  minThreshold: number;
  maxCapacity: number | null;
  suggestedOrderQuantity: number;
  supplierName: string | null;
  leadTimeDays: number | null;
  estimatedOrderCost: number;
}

export interface StockValuation {
  totalPartsCount: number;
  totalUnitsInStock: number;
  totalReservedUnits: number;
  totalStockValue: number;
  valueByCategory: Record<string, number>;
}

export interface MonthlyConsumptionStat {
  month: string;
  partReference: string;
  totalConsumedQuantity: number;
}

export interface SmartReserveRequest {
  maintenanceRequestId: number;
  partReference: string;
  quantity: number;
}

export interface SmartReserveResponse {
  reservationId: number | null;
  maintenanceRequestId: number;
  partReference: string;
  quantity: number;
  reservationStatus: string | null;
  maintenanceStatus: string | null;
  maintenancePriority: string | null;
  expiresAt: string | null;
  decision: string;
  reason: string;
}

export interface RepairKitRequest {
  leakDetectionId: string;
  reserve: boolean;
  maintenanceRequestId?: number | null;
}

export interface RepairKitResponse {
  leakDetectionId: string;
  riskLevel: string | null;
  buildingId: number | null;
  canFulfillNow: boolean;
  fulfillmentRate: number;
  estimatedKitCost: number;
  items: RepairKitItem[];
}

export interface RepairKitItem {
  requestedCategory: string;
  recommendedPartReference: string | null;
  recommendedPartName: string | null;
  recommendedQuantity: number;
  availableQuantity: number;
  available: boolean;
  substituteFor: string | null;
  supplierName: string | null;
  leadTimeDays: number | null;
  lineCost: number;
  note: string | null;
}

export interface ReadinessCheckRequest {
  items: { partReference: string; quantity: number }[];
  reserveIfAvailable: boolean;
}

export interface ReadinessCheckResponse {
  maintenanceRequestId: number;
  buildingId: number | null;
  buildingName: string | null;
  buildingCritical: boolean;
  maintenanceStatus: string | null;
  maintenancePriority: string | null;
  technicianAvailable: boolean;
  ready: boolean;
  readinessScore: number;
  estimatedPartsCost: number;
  estimatedDispatchAt: string | null;
  lines: ReadinessLine[];
  blockingReasons: string[];
}

export interface ReadinessLine {
  partReference: string;
  partName: string | null;
  requestedQuantity: number;
  availableQuantity: number;
  reservedNow: boolean;
  reservationId: number | null;
  status: string;
  substituteReference: string | null;
  leadTimeDays: number | null;
  storageLocation: string | null;
  lineCost: number;
}

export interface RestockPlanRequest {
  horizonDays?: number | null;
}

export interface RestockPlanResponse {
  horizonDays: number;
  activeInterventions: number;
  activeCriticalLeaks: number;
  totalEstimatedCost: number;
  items: RestockPlanItem[];
}

export interface RestockPlanItem {
  partId: number;
  reference: string;
  name: string;
  supplierName: string | null;
  leadTimeDays: number | null;
  quantityInStock: number;
  reservedQuantity: number;
  availableQuantity: number;
  projectedDemand: number;
  projectedDeficit: number;
  suggestedOrderQty: number;
  estimatedCost: number;
  priority: string;
  orderByDate: string | null;
  reason: string | null;
}
