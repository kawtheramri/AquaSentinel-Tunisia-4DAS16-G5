import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  MaintenanceActionRequest, MonthlyConsumptionStat, PartCategory, PartCategoryInput,
  PartStatus, ReadinessCheckRequest, ReadinessCheckResponse, RepairKitRequest,
  RepairKitResponse, Reservation, ReservationStatus, RestockPlanRequest,
  RestockPlanResponse, RestockSuggestion, SmartReserveRequest, SmartReserveResponse,
  SparePart, SparePartInput, StockAdjustmentRequest, StockMovement, StockReservationRequest,
  StockValuation, Supplier, SupplierInput
} from './piece.model';

@Injectable({ providedIn: 'root' })
export class PieceService {
  private http = inject(HttpClient);
  private parts = '/api/parts'; // toujours via la Gateway
  private categories = '/api/categories';
  private suppliers = '/api/suppliers';
  private reservations = '/api/reservations';
  private orchestration = '/api/parts/orchestration';

  // ----- Pièces -----
  getParts(params?: {
    categoryId?: number | null;
    supplierId?: number | null;
    status?: PartStatus | '';
    search?: string;
  }): Observable<SparePart[]> {
    let httpParams = new HttpParams();
    if (params?.categoryId != null) httpParams = httpParams.set('categoryId', params.categoryId);
    if (params?.supplierId != null) httpParams = httpParams.set('supplierId', params.supplierId);
    if (params?.status) httpParams = httpParams.set('status', params.status);
    if (params?.search?.trim()) httpParams = httpParams.set('search', params.search.trim());
    return this.http.get<SparePart[]>(this.parts, { params: httpParams });
  }

  getPart(id: number): Observable<SparePart> {
    return this.http.get<SparePart>(`${this.parts}/${id}`);
  }

  createPart(input: SparePartInput): Observable<SparePart> {
    return this.http.post<SparePart>(this.parts, input);
  }

  updatePart(id: number, input: SparePartInput): Observable<SparePart> {
    return this.http.put<SparePart>(`${this.parts}/${id}`, input);
  }

  deletePart(id: number): Observable<void> {
    return this.http.delete<void>(`${this.parts}/${id}`);
  }

  adjustStock(id: number, req: StockAdjustmentRequest): Observable<SparePart> {
    return this.http.patch<SparePart>(`${this.parts}/${id}/adjust`, req);
  }

  reserve(req: StockReservationRequest): Observable<Reservation> {
    return this.http.post<Reservation>(`${this.parts}/reserve`, req);
  }

  releaseByMaintenance(req: MaintenanceActionRequest): Observable<Reservation> {
    return this.http.post<Reservation>(`${this.parts}/release`, req);
  }

  confirmUsageByMaintenance(req: MaintenanceActionRequest): Observable<Reservation> {
    return this.http.post<Reservation>(`${this.parts}/confirm-usage`, req);
  }

  partReservations(id: number): Observable<Reservation[]> {
    return this.http.get<Reservation[]>(`${this.parts}/${id}/reservations`);
  }

  partMovements(id: number): Observable<StockMovement[]> {
    return this.http.get<StockMovement[]>(`${this.parts}/${id}/movements`);
  }

  restockSuggestions(): Observable<RestockSuggestion[]> {
    return this.http.get<RestockSuggestion[]>(`${this.parts}/restock-suggestions`);
  }

  valuation(): Observable<StockValuation> {
    return this.http.get<StockValuation>(`${this.parts}/valuation`);
  }

  monthlyStats(): Observable<MonthlyConsumptionStat[]> {
    return this.http.get<MonthlyConsumptionStat[]>(`${this.parts}/stats/monthly`);
  }

  ping(): Observable<string> {
    return this.http.get(`${this.parts}/ping`, { responseType: 'text' });
  }

  // ----- Catégories -----
  getCategories(): Observable<PartCategory[]> {
    return this.http.get<PartCategory[]>(this.categories);
  }

  createCategory(input: PartCategoryInput): Observable<PartCategory> {
    return this.http.post<PartCategory>(this.categories, input);
  }

  updateCategory(id: number, input: PartCategoryInput): Observable<PartCategory> {
    return this.http.put<PartCategory>(`${this.categories}/${id}`, input);
  }

  deleteCategory(id: number): Observable<void> {
    return this.http.delete<void>(`${this.categories}/${id}`);
  }

  // ----- Fournisseurs -----
  getSuppliers(): Observable<Supplier[]> {
    return this.http.get<Supplier[]>(this.suppliers);
  }

  createSupplier(input: SupplierInput): Observable<Supplier> {
    return this.http.post<Supplier>(this.suppliers, input);
  }

  updateSupplier(id: number, input: SupplierInput): Observable<Supplier> {
    return this.http.put<Supplier>(`${this.suppliers}/${id}`, input);
  }

  deleteSupplier(id: number): Observable<void> {
    return this.http.delete<void>(`${this.suppliers}/${id}`);
  }

  // ----- Réservations -----
  getReservations(params?: {
    maintenanceRequestId?: number | null;
    status?: ReservationStatus | '';
  }): Observable<Reservation[]> {
    let httpParams = new HttpParams();
    if (params?.maintenanceRequestId != null) {
      httpParams = httpParams.set('maintenanceRequestId', params.maintenanceRequestId);
    }
    if (params?.status) httpParams = httpParams.set('status', params.status);
    return this.http.get<Reservation[]>(this.reservations, { params: httpParams });
  }

  releaseReservation(id: number): Observable<Reservation> {
    return this.http.patch<Reservation>(`${this.reservations}/${id}/release`, {});
  }

  confirmUsageReservation(id: number): Observable<Reservation> {
    return this.http.patch<Reservation>(`${this.reservations}/${id}/confirm-usage`, {});
  }

  reservationMovements(id: number): Observable<StockMovement[]> {
    return this.http.get<StockMovement[]>(`${this.reservations}/${id}/movements`);
  }

  // ----- Orchestration -----
  smartReserve(req: SmartReserveRequest): Observable<SmartReserveResponse> {
    return this.http.post<SmartReserveResponse>(`${this.orchestration}/reservations/smart-reserve`, req);
  }

  recommendRepairKit(req: RepairKitRequest): Observable<RepairKitResponse> {
    return this.http.post<RepairKitResponse>(`${this.orchestration}/repair-kits/recommend`, req);
  }

  readinessCheck(maintenanceRequestId: number, req: ReadinessCheckRequest): Observable<ReadinessCheckResponse> {
    return this.http.post<ReadinessCheckResponse>(
      `${this.orchestration}/interventions/${maintenanceRequestId}/readiness-check`, req);
  }

  generateRestockPlan(req: RestockPlanRequest): Observable<RestockPlanResponse> {
    return this.http.post<RestockPlanResponse>(`${this.orchestration}/restock-plan/generate`, req);
  }
}

/** Message lisible : reprend celui du backend, ou celui du circuit breaker de la Gateway. */
export function describeError(err: HttpErrorResponse): string {
  if (!err.status) return 'Gateway injoignable.';
  if (err.status === 504) return 'Réponse trop lente : la Gateway a coupé la requête (504). Réessayez.';
  return `${err.error?.message ?? err.error?.error ?? 'Erreur'} (${err.status})`;
}
