import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AssignmentResult, CompleteInterventionDTO, CreateMaintenanceRequest,
  EstimateRequest, EstimateResponse, MaintenanceRequest,
  PartUsage, ReservationResult, UpdateMaintenanceRequest
} from './maintenance-request.model';

@Injectable({ providedIn: 'root' })
export class MaintenanceRequestService {
  private http = inject(HttpClient);
  private readonly url = '/api/maintenance-requests'; // toujours via la Gateway

  getAll(): Observable<MaintenanceRequest[]> {
    return this.http.get<MaintenanceRequest[]>(this.url);
  }

  getById(id: number): Observable<MaintenanceRequest> {
    return this.http.get<MaintenanceRequest>(`${this.url}/${id}`);
  }

  create(payload: CreateMaintenanceRequest): Observable<MaintenanceRequest> {
    return this.http.post<MaintenanceRequest>(this.url, payload);
  }

  update(id: number, payload: UpdateMaintenanceRequest): Observable<MaintenanceRequest> {
    return this.http.put<MaintenanceRequest>(`${this.url}/${id}`, payload);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }

  assign(id: number): Observable<AssignmentResult> {
    return this.http.post<AssignmentResult>(`${this.url}/${id}/assign`, null);
  }

  reserveParts(id: number, parts: Array<{ partReference: string; quantity: number }>): Observable<ReservationResult> {
    return this.http.post<ReservationResult>(`${this.url}/${id}/reserve-parts`, { parts });
  }

  complete(id: number, dto: CompleteInterventionDTO): Observable<MaintenanceRequest> {
    return this.http.post<MaintenanceRequest>(`${this.url}/${id}/complete`, dto);
  }

  fromAlert(leakDetectionId: string): Observable<MaintenanceRequest> {
    return this.http.post<MaintenanceRequest>(`${this.url}/from-alert/${leakDetectionId}`, null);
  }

  estimate(id: number, input?: EstimateRequest): Observable<EstimateResponse> {
    return this.http.post<EstimateResponse>(`${this.url}/${id}/estimate`, input ?? {});
  }

  // ----- Pièces utilisées -----

  getParts(requestId: number): Observable<PartUsage[]> {
    return this.http.get<PartUsage[]>(`${this.url}/${requestId}/parts`);
  }

  createPart(requestId: number, part: { partReference: string; quantity: number; unitPrice: number; reservationStatus?: string | null }): Observable<PartUsage> {
    return this.http.post<PartUsage>(`${this.url}/${requestId}/parts`, part);
  }

  updatePart(requestId: number, partId: number, part: { partReference: string; quantity: number; unitPrice: number; reservationStatus?: string | null }): Observable<PartUsage> {
    return this.http.put<PartUsage>(`${this.url}/${requestId}/parts/${partId}`, part);
  }

  deletePart(requestId: number, partId: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${requestId}/parts/${partId}`);
  }

  /** Message lisible à partir de la réponse d'erreur du backend (format GlobalExceptionHandler). */
  describeError(err: HttpErrorResponse): string {
    if (!err.status) return 'Gateway injoignable.';
    if (err.status === 504) return 'Réponse trop lente : la Gateway a coupé la requête (504). Réessayez.';
    return `${err.error?.message ?? err.error?.error ?? 'Erreur'} (${err.status})`;
  }
}

/** Message lisible à partir de la réponse d'erreur du backend (format GlobalExceptionHandler). */
export function describeError(err: HttpErrorResponse): string {
  if (!err.status) return 'Gateway injoignable.';
  if (err.status === 504) return 'Réponse trop lente : la Gateway a coupé la requête (504). Réessayez.';
  return `${err.error?.message ?? err.error?.error ?? 'Erreur'} (${err.status})`;
}
