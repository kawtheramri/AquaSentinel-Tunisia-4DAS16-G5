import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export interface Invoice {
  id: number;
  invoiceNumber: string;
  buildingId: number;
  periodStart: string;
  periodEnd: string;
  consumptionM3: number;
  quotaM3: number;
  surchargeAmount: number;
  totalAmount: number;
  status: 'DRAFT' | 'PROVISIONAL' | 'FINAL' | 'PAID' | 'CANCELLED';
}

export interface Projection {
  lastReadingDate: string;
  consumedM3: number;
  projectedM3: number;
  quotaM3: number;
  projectedAmount: number;
  risk: 'OK' | 'WARNING' | 'EXCEEDED';
}

export interface Proposal {
  category: string;
  occupants: number;
  recommendedQuotaM3: number;
  scenarios: { label: string; consumptionM3: number; surcharge: number; total: number }[];
}

export interface QuotaAlert {
  id: number;
  billingMonth: string;
  level: 'WARNING' | 'EXCEEDED';
  consumedM3: number;
  quotaM3: number;
  projectedM3: number;
}

/** Tous les appels passent par la Gateway. */
@Injectable({ providedIn: 'root' })
export class BillingService {
  private http = inject(HttpClient);

  invoices(buildingId: number): Observable<Invoice[]> {
    return this.http.get<Invoice[]>(`/api/invoices?buildingId=${buildingId}`);
  }

  generate(buildingId: number, periodStart: string, periodEnd: string): Observable<Invoice> {
    return this.http.post<Invoice>('/api/billing/invoices/generate', { buildingId, periodStart, periodEnd });
  }

  adjust(invoiceId: number, maintenanceRequestId: number): Observable<{ savedAmount: number; removedM3: number }> {
    return this.http.post<{ savedAmount: number; removedM3: number }>(
      `/api/billing/invoices/${invoiceId}/leak-adjustment?maintenanceRequestId=${maintenanceRequestId}`, {});
  }

  setStatus(invoiceId: number, status: string): Observable<Invoice> {
    return this.http.patch<Invoice>(`/api/invoices/${invoiceId}/status?value=${status}`, {});
  }

  remove(invoiceId: number): Observable<void> {
    return this.http.delete<void>(`/api/invoices/${invoiceId}`);
  }

  projection(buildingId: number, month: string): Observable<Projection> {
    return this.http.get<Projection>(`/api/billing/projection/${buildingId}?month=${month}`);
  }

  proposal(buildingId: number): Observable<Proposal> {
    return this.http.get<Proposal>(`/api/billing/tariff-proposal/${buildingId}?days=31`);
  }

  alerts(buildingId: number): Observable<QuotaAlert[]> {
    return this.http.get<QuotaAlert[]>(`/api/billing/quota-alerts?buildingId=${buildingId}`);
  }
}
