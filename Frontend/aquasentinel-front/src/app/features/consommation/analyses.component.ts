import { Component, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError } from '../fuites/leak.service';
import { localNow, WaterService } from './water.service';
import { BillEstimate, SilentMeters } from './water.model';

@Component({
  selector: 'app-conso-analyses',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent,
            CardBodyComponent, TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header>
      <strong>Facture estimée du mois</strong>
      <div class="small text-body-secondary">Croise les relevés avec Bâtiments et Facturation</div>
    </c-card-header>
    <c-card-body>
      <form class="d-flex flex-wrap gap-2 align-items-end mb-3" (ngSubmit)="estimate()">
        <div>
          <label class="form-label" for="an-building">Bâtiment</label>
          <input id="an-building" name="buildingId" type="number" min="1" class="form-control" style="width: 8rem"
                 [(ngModel)]="buildingId" />
        </div>
        <div>
          <label class="form-label" for="an-month">Mois</label>
          <input id="an-month" name="month" type="month" class="form-control" [(ngModel)]="month" />
        </div>
        <button cButton type="submit" color="primary" variant="outline" [disabled]="billLoading()">Estimer</button>
      </form>

      @if (billLoading()) { <div class="text-body-secondary">Calcul en cours…</div> }
      @if (billError()) { <div class="alert alert-warning mb-0" role="alert">{{ billError() }}</div> }

      @if (bill(); as b) {
        <h6>Bâtiment #{{ b.buildingId }} {{ b.buildingCode }} : {{ b.totalAmount | number:'1.3-3' }} TND</h6>
        <ul class="mb-0">
          <li>Catégorie : {{ b.category }}</li>
          <li>Consommé : {{ b.consumedM3 | number:'1.0-3' }} m³ en {{ b.measuredDays }} jour(s)</li>
          <li>Prévu pour le mois : {{ b.projectedM3 | number:'1.0-3' }} m³</li>
          <li>Eau : {{ b.waterAmount | number:'1.3-3' }} TND, frais fixes : {{ b.fixedFee | number:'1.3-3' }} TND,
            taxe : {{ b.taxAmount | number:'1.3-3' }} TND</li>
        </ul>
      }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Compteurs silencieux</strong>
      <div class="small text-body-secondary">Compteurs actifs sans relevé, croisés avec Bâtiments et Interventions</div>
    </c-card-header>
    <c-card-body>
      <form class="d-flex flex-wrap gap-2 align-items-end mb-3" (ngSubmit)="findSilent()">
        <div>
          <label class="form-label" for="an-days">Jours sans relevé</label>
          <input id="an-days" name="days" type="number" min="1" class="form-control" style="width: 8rem"
                 [(ngModel)]="days" />
        </div>
        <button cButton type="submit" color="primary" variant="outline" [disabled]="silentLoading()">Rechercher</button>
      </form>

      @if (silentLoading()) { <div class="text-body-secondary">Recherche en cours…</div> }
      @if (silentError()) { <div class="alert alert-warning mb-0" role="alert">{{ silentError() }}</div> }

      @if (silent(); as r) {
        @if (!r.maintenanceDisponible) {
          <div class="alert alert-warning" role="alert">
            Service Interventions indisponible : les interventions en cours ne sont pas prises en compte.
          </div>
        }
        <table cTable hover align="middle" responsive>
          <thead><tr>
            <th>Bâtiment</th><th>Compteur</th><th>Dernier relevé</th>
            <th class="text-end">Jours sans relevé</th><th>Verdict</th>
          </tr></thead>
          <tbody>
            @for (m of r.meters; track m.meterRef) {
              <tr>
                <td>#{{ m.buildingId }} {{ m.buildingCode }}</td>
                <td>{{ m.meterRef }}</td>
                <td>{{ m.lastReadingAt ? (m.lastReadingAt | date:'dd/MM/yyyy HH:mm') : 'Jamais' }}</td>
                <td class="text-end fw-semibold">{{ m.silentDays ?? '-' }}</td>
                <td><c-badge [color]="m.verdict === 'A_VERIFIER' ? 'danger' : 'info'">{{ m.verdict }}</c-badge></td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="text-center text-body-secondary py-3">Aucun compteur silencieux</td></tr>
            }
          </tbody>
        </table>
      }
    </c-card-body>
  </c-card>
  `
})
export class AnalysesComponent {
  private service = inject(WaterService);

  buildingId = signal<number | null>(1);
  month = signal(localNow().slice(0, 7));
  bill = signal<BillEstimate | null>(null);
  billLoading = signal(false);
  billError = signal('');

  days = signal<number | null>(7);
  silent = signal<SilentMeters | null>(null);
  silentLoading = signal(false);
  silentError = signal('');

  estimate(): void {
    const buildingId = this.buildingId();
    this.bill.set(null);
    this.billError.set('');
    if (!buildingId || buildingId < 1 || !this.month()) {
      this.billError.set('Indiquez un bâtiment et un mois.');
      return;
    }
    this.billLoading.set(true);
    this.service.billEstimate(buildingId, this.month() + '-01').subscribe({
      next: b => { this.bill.set(b); this.billLoading.set(false); },
      error: e => { this.billError.set(describeError(e)); this.billLoading.set(false); }
    });
  }

  findSilent(): void {
    const days = this.days();
    this.silent.set(null);
    this.silentError.set('');
    if (!days || days < 1) { this.silentError.set('Indiquez un nombre de jours positif.'); return; }
    this.silentLoading.set(true);
    this.service.silentMeters(days).subscribe({
      next: r => { this.silent.set(r); this.silentLoading.set(false); },
      error: e => { this.silentError.set(describeError(e)); this.silentLoading.set(false); }
    });
  }
}
