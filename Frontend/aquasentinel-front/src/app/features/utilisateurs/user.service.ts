import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Page, PerformanceReport, Recommendation, RegisterUser, RoleName,
  SafeDeactivation, User, UserStatus, Workload
} from './user.model';

/** Tous les appels passent par la Gateway (proxy Angular /api -> Gateway). */
@Injectable({ providedIn: 'root' })
export class UserService {
  private http = inject(HttpClient);
  private readonly url = '/api/users';

  list(role?: RoleName | 'ALL', status?: UserStatus | 'ALL'): Observable<Page<User>> {
    let params = new HttpParams().set('page', 0).set('size', 100);
    if (role && role !== 'ALL') params = params.set('role', role);
    if (status && status !== 'ALL') params = params.set('status', status);
    return this.http.get<Page<User>>(this.url, { params });
  }

  create(payload: RegisterUser): Observable<User> {
    return this.http.post<User>(this.url, payload);
  }

  reactivate(id: number): Observable<User> {
    return this.http.patch<User>(`${this.url}/${id}/reactivate`, {});
  }

  /** S2 : refusée (409) si le technicien a une intervention en cours. */
  deactivateSafely(id: number): Observable<SafeDeactivation> {
    return this.http.patch<SafeDeactivation>(`${this.url}/${id}/deactivate-safely`, {});
  }

  /** Déclenche l'événement asynchrone user.technician.unavailable. */
  declareLeave(id: number, from: string, until?: string): Observable<unknown> {
    return this.http.post(`${this.url}/${id}/technician-profile/leave`, { from, until: until || null });
  }

  setAvailability(id: number, availability: string): Observable<unknown> {
    return this.http.patch(`${this.url}/${id}/technician-profile/availability`, { availability });
  }

  /** S1 */
  workload(id: number): Observable<Workload> {
    return this.http.get<Workload>(`${this.url}/${id}/workload`);
  }

  /** S4 */
  performance(id: number): Observable<PerformanceReport> {
    return this.http.get<PerformanceReport>(`${this.url}/${id}/performance-report`);
  }

  /** S3 */
  recommend(buildingId: number, speciality?: string): Observable<Recommendation> {
    let params = new HttpParams().set('buildingId', buildingId);
    if (speciality) params = params.set('speciality', speciality);
    return this.http.get<Recommendation>(`${this.url}/technicians/recommendation`, { params });
  }
}
