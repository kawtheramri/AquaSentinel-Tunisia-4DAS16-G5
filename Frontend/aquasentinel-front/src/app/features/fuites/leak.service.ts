import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Leak } from './leak.model';

@Injectable({ providedIn: 'root' })
export class LeakService {
  private http = inject(HttpClient);
  private base = '/api/leaks'; // toujours via la Gateway

  getAll(): Observable<Leak[]> {
    return this.http.get<Leak[]>(this.base);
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
}
