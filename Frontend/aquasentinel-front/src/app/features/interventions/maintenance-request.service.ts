import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { CreateMaintenanceRequest, MaintenanceRequest } from './maintenance-request.model';

@Injectable({ providedIn: 'root' })
export class MaintenanceRequestService {
  private http = inject(HttpClient);
  private readonly url = '/api/maintenance-requests';

  getAll(): Observable<MaintenanceRequest[]> {
    return this.http.get<MaintenanceRequest[]>(this.url);
  }

  create(payload: CreateMaintenanceRequest): Observable<MaintenanceRequest> {
    return this.http.post<MaintenanceRequest>(this.url, payload);
  }
}
