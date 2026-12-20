import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { LeakService } from './leak.service';
import { Leak, LeakStatus, RiskLevel } from './leak.model';

@Component({
  selector: 'app-fuites',
  standalone: true,
  imports: [DatePipe, DecimalPipe, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Détection des fuites</strong>
        <div class="small text-body-secondary">GET /api/leaks via la Gateway</div>
      </div>
      <div class="d-flex gap-2">
        @for (f of filters; track f.value) {
          <button cButton size="sm" [color]="filter() === f.value ? 'primary' : 'secondary'"
                  variant="outline" [active]="filter() === f.value" (click)="filter.set(f.value)">
            {{ f.label }}
          </button>
        }
        <button cButton size="sm" color="info" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-info">{{ message() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th>Bâtiment</th><th>Détectée le</th><th>Méthode</th>
            <th class="text-end">Mesuré</th><th class="text-end">Attendu</th>
            <th class="text-end">Perte (m³/j)</th><th>Risque</th><th>Statut</th><th>Actions</th>
          </tr>
        </thead>
        <tbody>
          @for (l of filtered(); track l.id) {
            <tr>
              <td>#{{ l.buildingId }}</td>
              <td>{{ l.detectedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td class="small">{{ l.method ?? '—' }}</td>
              <td class="text-end">{{ l.measuredValue | number:'1.0-2' }}</td>
              <td class="text-end">{{ l.expectedValue | number:'1.0-2' }}</td>
              <td class="text-end fw-semibold">{{ l.estimatedLossM3Day | number:'1.0-2' }}</td>
              <td><c-badge [color]="riskColor(l.riskLevel)">{{ l.riskLevel }}</c-badge></td>
              <td><c-badge [color]="statusColor(l.status)" textColor="white">{{ l.status }}</c-badge></td>
              <td class="d-flex gap-1">
                <button cButton size="sm" color="secondary" variant="outline"
                        (click)="recheck(l)" title="S1 : contre-vérifier avec Water">Revérifier</button>
                @if (l.status === 'NEW') {
                  <button cButton size="sm" color="danger"
                          (click)="confirm(l)" title="A2 : publie leak.confirmed">Confirmer</button>
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="9" class="text-center text-body-secondary py-4">
              {{ loading() ? 'Chargement…' : 'Aucune fuite' }}
            </td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `
})
export class FuitesComponent implements OnInit {
  private service = inject(LeakService);

  leaks = signal<Leak[]>([]);
  loading = signal(false);
  error = signal('');
  message = signal('');
  filter = signal<LeakStatus | 'ALL'>('ALL');

  filters: { label: string; value: LeakStatus | 'ALL' }[] = [
    { label: 'Toutes', value: 'ALL' },
    { label: 'Nouvelles', value: 'NEW' },
    { label: 'Vérifiées', value: 'VERIFIED' },
    { label: 'Résolues', value: 'RESOLVED' },
    { label: 'Fausses alertes', value: 'FALSE_POSITIVE' }
  ];

  filtered = computed(() =>
    this.filter() === 'ALL' ? this.leaks() : this.leaks().filter(l => l.status === this.filter()));

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getAll().subscribe({
      next: data => { this.leaks.set(data); this.loading.set(false); },
      error: err => { this.error.set(`Gateway injoignable (${err.status})`); this.loading.set(false); }
    });
  }

  recheck(l: Leak): void {
    this.error.set('');
    this.message.set('');
    this.service.crossCheck(l.id).subscribe({
      next: r => this.message.set(`Contre-vérification (Water) : ${r?.verdict ?? JSON.stringify(r)}`),
      error: e => {
        if (e.status === 503) {
          this.error.set('Service Consommation (Water) indisponible : contre-vérification impossible (mode dégradé).');
        } else {
          this.error.set(`Contre-vérification impossible (${e.status})`);
        }
      }
    });
  }

  confirm(l: Leak): void {
    this.service.confirm(l.id).subscribe({
      next: () => { this.message.set('Fuite confirmée, événement leak.confirmed publié.'); this.load(); },
      error: e => this.error.set(`Confirmation impossible (${e.status})`)
    });
  }

  riskColor(r: RiskLevel): string {
    return { CRITICAL: 'danger', HIGH: 'warning', MEDIUM: 'info', LOW: 'success' }[r] ?? 'secondary';
  }

  statusColor(s: LeakStatus): string {
    return { NEW: 'primary', VERIFIED: 'warning', RESOLVED: 'success', FALSE_POSITIVE: 'secondary' }[s] ?? 'secondary';
  }
}
