import { Injectable, computed, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { KeycloakAuthService } from '../../core/auth/keycloak-auth.service';
import {
  BillEstimate, Correction, LastIndex, LeakShare, Measurement, MeasurementInput, PeriodType,
  SilentMeters, Summary, WaterEvents
} from './water.model';

@Injectable({ providedIn: 'root' })
export class WaterService {
  private http = inject(HttpClient);
  private auth = inject(KeycloakAuthService);

  // le backend renvoie 403 aux autres rôles : on cache les boutons d'écriture
  readonly canWrite = computed(() => this.auth.hasAnyRole(['ADMIN', 'GESTIONNAIRE']));
  private measurements = '/api/measurements'; // toujours via la Gateway
  private summaries = '/api/summaries';

  // ----- Relevés -----
  getMeasurements(buildingId: number | null): Observable<Measurement[]> {
    return this.http.get<Measurement[]>(this.measurements, { params: byBuilding(buildingId) });
  }

  createMeasurement(m: MeasurementInput): Observable<Measurement> {
    return this.http.post<Measurement>(this.measurements, m);
  }

  updateMeasurement(id: number, m: MeasurementInput): Observable<Measurement> {
    return this.http.put<Measurement>(`${this.measurements}/${id}`, m);
  }

  lastIndex(meterRef: string): Observable<LastIndex> {
    return this.http.get<LastIndex>(`${this.measurements}/meters/${encodeURIComponent(meterRef)}/last`);
  }

  deleteMeasurement(id: number): Observable<void> {
    return this.http.delete<void>(`${this.measurements}/${id}`);
  }

  correct(id: number, newIndexM3: number, reason: string): Observable<Correction> {
    return this.http.post<Correction>(`${this.measurements}/${id}/corrections`, { newIndexM3, reason });
  }

  getCorrections(id: number): Observable<Correction[]> {
    return this.http.get<Correction[]>(`${this.measurements}/${id}/corrections`);
  }

  // ----- Bilans -----
  getSummaries(buildingId: number | null): Observable<Summary[]> {
    return this.http.get<Summary[]>(this.summaries, { params: byBuilding(buildingId) });
  }

  computeSummary(buildingId: number, periodType: PeriodType, periodStart: string): Observable<Summary> {
    return this.http.post<Summary>(`${this.summaries}/compute`, null, {
      params: { buildingId, periodType, periodStart }
    });
  }

  deleteSummary(id: number): Observable<void> {
    return this.http.delete<void>(`${this.summaries}/${id}`);
  }

  leakShare(id: number): Observable<LeakShare> {
    return this.http.get<LeakShare>(`${this.summaries}/${id}/leak-share`);
  }

  // ----- Analyses -----
  billEstimate(buildingId: number, month: string): Observable<BillEstimate> {
    return this.http.get<BillEstimate>(`${this.summaries}/bill-estimate`, { params: { buildingId, month } });
  }

  silentMeters(days: number): Observable<SilentMeters> {
    return this.http.get<SilentMeters>(`${this.measurements}/silent-meters`, { params: { days } });
  }

  // ----- Événements et instances -----
  events(): Observable<WaterEvents> {
    return this.http.get<WaterEvents>(`${this.measurements}/events`);
  }

  ping(): Observable<string> {
    return this.http.get(`${this.measurements}/ping`, { responseType: 'text' });
  }
}

function byBuilding(buildingId: number | null): HttpParams {
  return buildingId ? new HttpParams().set('buildingId', buildingId) : new HttpParams();
}

/** Date et heure locales au format des champs du navigateur (yyyy-MM-ddTHH:mm). */
export function localNow(): string {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}
