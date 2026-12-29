import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  DetectionRule, DetectionRuleInput, Diagnostic, Drift, Leak, LeakHistory, LeakInput,
  Priorities, RepairOrReplace
} from './leak.model';

@Injectable({ providedIn: 'root' })
export class LeakService {
  private http = inject(HttpClient);
  private base = '/api/leaks'; // toujours via la Gateway
  private rules = '/api/rules';

  // ----- Fuites -----
  getAll(): Observable<Leak[]> {
    return this.http.get<Leak[]>(this.base);
  }

  create(leak: LeakInput): Observable<Leak> {
    return this.http.post<Leak>(this.base, leak);
  }

  update(id: string, leak: LeakInput): Observable<Leak> {
    return this.http.put<Leak>(`${this.base}/${id}`, leak);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  verify(id: string, verifiedBy: string, comment: string): Observable<Leak> {
    return this.http.patch<Leak>(`${this.base}/${id}/verify`, { verifiedBy, comment });
  }

  falsePositive(id: string, verifiedBy: string, comment: string): Observable<Leak> {
    return this.http.patch<Leak>(`${this.base}/${id}/false-positive`, { verifiedBy, comment });
  }

  history(id: string): Observable<LeakHistory[]> {
    return this.http.get<LeakHistory[]>(`${this.base}/${id}/history`);
  }

  ping(): Observable<string> {
    return this.http.get(`${this.base}/ping`, { responseType: 'text' });
  }

  crossCheck(id: string): Observable<any> {
    return this.http.get(`${this.base}/${id}/cross-check`);
  }

  confirm(id: string): Observable<any> {
    return this.http.post(`${this.base}/${id}/confirm`, {});
  }

  // ----- Analyses -----
  priorities(): Observable<Priorities> {
    return this.http.get<Priorities>(`${this.base}/priorities`);
  }

  diagnostic(buildingId: number): Observable<Diagnostic> {
    return this.http.get<Diagnostic>(`${this.base}/diagnostic/${buildingId}`);
  }

  drift(buildingId: number, days: number): Observable<Drift> {
    return this.http.get<Drift>(`${this.base}/drift`, { params: { buildingId, days } });
  }

  repairOrReplace(buildingId: number): Observable<RepairOrReplace> {
    return this.http.get<RepairOrReplace>(`${this.base}/buildings/${buildingId}/repair-or-replace`);
  }

  // ----- Règles de détection -----
  getRules(): Observable<DetectionRule[]> {
    return this.http.get<DetectionRule[]>(this.rules);
  }

  createRule(rule: DetectionRuleInput): Observable<DetectionRule> {
    return this.http.post<DetectionRule>(this.rules, rule);
  }

  updateRule(id: string, rule: DetectionRuleInput): Observable<DetectionRule> {
    return this.http.put<DetectionRule>(`${this.rules}/${id}`, rule);
  }

  deleteRule(id: string): Observable<void> {
    return this.http.delete<void>(`${this.rules}/${id}`);
  }
}

/** Message lisible : reprend celui du backend, ou un message convivial si le service est indisponible. */
export function describeError(err: HttpErrorResponse): string {
  if (!err.status) return 'Service momentanément indisponible. Réessayez dans quelques instants.';
  if (err.status === 504) return 'Réponse trop lente : réessayez dans quelques instants.';
  return `${err.error?.message ?? err.error?.error ?? 'Erreur'} (${err.status})`;
}
