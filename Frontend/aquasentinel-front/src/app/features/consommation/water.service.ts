import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  BillEstimate, Correction, LeakShare, Measurement, MeasurementInput, PeriodType, SilentMeters, Summary
} from './water.model';

@Injectable({ providedIn: 'root' })
export class WaterService {
  private http = inject(HttpClient);
  private measurements = '/api/measurements'; // toujours via la Gateway
  private summaries = '/api/summaries';

  // ----- Relevés -----
  getMeasurements(): Observable<Measurement[]> {
    return this.http.get<Measurement[]>(this.measurements);
  }

  createMeasurement(m: MeasurementInput): Observable<Measurement> {
    return this.http.post<Measurement>(this.measurements, m);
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
  getSummaries(): Observable<Summary[]> {
    return this.http.get<Summary[]>(this.summaries);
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
}

/** Date et heure locales au format des champs du navigateur (yyyy-MM-ddTHH:mm). */
export function localNow(): string {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}
