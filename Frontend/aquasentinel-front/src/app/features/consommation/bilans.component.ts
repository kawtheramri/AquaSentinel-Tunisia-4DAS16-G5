import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError } from '../fuites/leak.service';
import { localNow, WaterService } from './water.service';
import { LeakShare, PeriodType, Summary } from './water.model';

type RowPanel = 'share' | 'delete';

@Component({
  selector: 'app-conso-bilans',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent,
            CardBodyComponent, TableDirective, BadgeComponent, ButtonDirective],
  template: `
  @if (canWrite()) {
  <c-card class="mb-4">
    <c-card-header><strong>Calculer un bilan</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="compute()">
        <div class="col-md-2"><label class="form-label" for="b-building">Bâtiment</label>
          <input id="b-building" name="buildingId" type="number" min="1" class="form-control" [(ngModel)]="buildingId" /></div>
        <div class="col-md-3"><label class="form-label" for="b-period">Période</label>
          <select id="b-period" name="periodType" class="form-select" [(ngModel)]="periodType">
            @for (p of periods; track p.value) { <option [value]="p.value">{{ p.label }}</option> }
          </select></div>
        <div class="col-md-3"><label class="form-label" for="b-start">Début</label>
          <input id="b-start" name="periodStart" type="date" class="form-control" [(ngModel)]="periodStart" /></div>
        <div class="col-auto">
          <button cButton type="submit" color="primary" [disabled]="saving()">Calculer</button>
        </div>
      </form>
      @if (periodType() === 'MONTH') {
        <div class="small text-body-secondary mt-2">Pour un mois, le bilan commence toujours le 1er.</div>
      }
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
    </c-card-body>
  </c-card>
  }

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Bilans</strong>
        <div class="small text-body-secondary">Bilans de consommation et part des fuites par période</div>
      </div>
      <div class="d-flex flex-wrap gap-2">
        <input type="number" min="1" class="form-control form-control-sm" style="width: 8rem" placeholder="Bâtiment"
               aria-label="Filtrer par bâtiment" id="b-filter" [ngModel]="building()" (ngModelChange)="building.set($event); load()" />
        <button cButton size="sm" color="info" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-info">{{ message() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th>Bâtiment</th><th>Période</th><th>Du</th><th>Au</th>
            <th class="text-end">Total (m³)</th><th class="text-end">Relevés</th>
            <th class="text-end">Variation (%)</th>
          </tr>
        </thead>
        <tbody>
          @for (s of summaries(); track s.id) {
            <tr class="summary-row">
              <td>#{{ s.buildingId }}</td>
              <td><c-badge color="info">{{ s.periodType }}</c-badge></td>
              <td>{{ s.periodStart | date:'dd/MM/yyyy' }}</td>
              <td>{{ s.periodEnd | date:'dd/MM/yyyy' }}</td>
              <td class="text-end fw-semibold">{{ s.totalM3 | number:'1.0-3' }}</td>
              <td class="text-end">{{ s.measurementCount }}</td>
              <td class="text-end">{{ s.variationPct === null ? '-' : (s.variationPct | number:'1.0-2') }}</td>
            </tr>
            <tr>
              <td colspan="7" class="pt-0">
                <div class="d-flex flex-wrap gap-1">
                  <button cButton size="sm" color="primary" variant="outline"
                          (click)="open(s, 'share')" title="S2 : appelle Leak Detection">Part des fuites</button>
                  @if (canWrite()) {
                    <button cButton size="sm" color="danger" variant="outline" (click)="open(s, 'delete')">Supprimer</button>
                  }
                </div>
              </td>
            </tr>
            @if (panelId() === s.id) {
              <tr>
                <td colspan="7" class="bg-body-tertiary">
                  @if (panel() === 'delete') {
                    <div class="d-flex flex-wrap gap-2 align-items-center">
                      <span>Supprimer ce bilan ?</span>
                      <button cButton size="sm" color="danger" [disabled]="saving()" (click)="remove(s)">Oui, supprimer</button>
                      <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                    </div>
                  } @else {
                    <strong>Part des fuites</strong>
                    @if (share(); as r) {
                      <ul class="my-2">
                        <li>Total : {{ r.totalM3 | number:'1.0-3' }} m³</li>
                        <li>Perdu : {{ r.leakM3 | number:'1.0-3' }} m³, soit {{ r.leakPct | number:'1.0-2' }} %</li>
                        <li>Consommation nette : {{ r.netM3 | number:'1.0-3' }} m³</li>
                        <li>Fuites ouvertes : {{ r.openLeaks }}, réparées : {{ r.repairedLeaks }}</li>
                      </ul>
                    } @else { <div class="text-body-secondary">Chargement…</div> }
                    <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr><td colspan="7" class="text-center text-body-secondary py-4">
              {{ loading() ? 'Chargement…' : 'Aucun bilan' }}
            </td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `,
  styles: `.summary-row > td { border-bottom: 0; }`
})
export class BilansComponent implements OnInit {
  private service = inject(WaterService);
  canWrite = this.service.canWrite;

  summaries = signal<Summary[]>([]);
  building = signal<number | null>(null);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');
  formError = signal('');

  periods: { label: string; value: PeriodType }[] = [
    { label: 'Jour', value: 'DAY' },
    { label: 'Semaine', value: 'WEEK' },
    { label: 'Mois', value: 'MONTH' }
  ];
  buildingId = signal<number | null>(1);
  periodType = signal<PeriodType>('MONTH');
  periodStart = signal(localNow().slice(0, 10));

  panel = signal<RowPanel | null>(null);
  panelId = signal<number | null>(null);
  share = signal<LeakShare | null>(null);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getSummaries(this.building()).subscribe({
      next: data => {
        this.summaries.set(data.sort((a, b) => b.periodStart.localeCompare(a.periodStart) || b.id - a.id));
        this.loading.set(false);
      },
      error: e => { this.error.set(describeError(e)); this.loading.set(false); }
    });
  }

  compute(): void {
    this.formError.set('');
    this.message.set('');
    const buildingId = this.buildingId();
    let start = this.periodStart();
    if (!buildingId || buildingId < 1) { this.formError.set('Indiquez un numéro de bâtiment.'); return; }
    if (!start) { this.formError.set('Indiquez une date de début.'); return; }
    if (this.periodType() === 'MONTH') start = start.slice(0, 7) + '-01';

    this.saving.set(true);
    this.service.computeSummary(buildingId, this.periodType(), start).subscribe({
      next: s => this.actionDone(`Bilan calculé : ${s.totalM3} m³ sur ${s.measurementCount} relevé(s).`),
      error: e => { this.saving.set(false); this.formError.set(describeError(e)); }
    });
  }

  open(s: Summary, panel: RowPanel): void {
    this.panel.set(panel);
    this.panelId.set(s.id);
    this.error.set('');
    this.message.set('');
    if (panel !== 'share') return;
    this.share.set(null);
    this.service.leakShare(s.id).subscribe({
      next: r => { if (this.panelId() === s.id) this.share.set(r); },
      error: e => { this.closePanel(); this.error.set(describeError(e)); }
    });
  }

  closePanel(): void {
    this.panel.set(null);
    this.panelId.set(null);
  }

  remove(s: Summary): void {
    this.error.set('');
    this.saving.set(true);
    this.service.deleteSummary(s.id).subscribe({
      next: () => this.actionDone('Bilan supprimé.'),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  private actionDone(message: string): void {
    this.saving.set(false);
    this.closePanel();
    this.message.set(message);
    this.load();
  }
}
