import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError } from '../fuites/leak.service';
import { localNow, WaterService } from './water.service';
import { Correction, Measurement, MeasureSource, MeasureStatus, SOURCES } from './water.model';
import { BilansComponent } from './bilans.component';
import { AnalysesComponent } from './analyses.component';

/** Panneau ouvert sous une ligne du tableau. */
type RowPanel = 'correct' | 'history' | 'delete';
type Tab = 'releves' | 'bilans' | 'analyses';

@Component({
  selector: 'app-consommation',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective, BilansComponent, AnalysesComponent],
  template: `
  <ul class="nav nav-tabs mb-4" role="tablist">
    @for (t of tabs; track t.value) {
      <li class="nav-item" role="presentation">
        <button type="button" class="nav-link" role="tab" [id]="'tab-' + t.value"
                [class.active]="tab() === t.value" [attr.aria-selected]="tab() === t.value"
                [attr.aria-controls]="'panel-' + t.value" (click)="tab.set(t.value)">{{ t.label }}</button>
      </li>
    }
  </ul>

  <div id="panel-releves" role="tabpanel" aria-labelledby="tab-releves" [hidden]="tab() !== 'releves'">
  <c-card class="mb-4">
    <c-card-header><strong>Nouveau relevé</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="create()">
        <div class="col-md-2"><label class="form-label" for="w-building">Bâtiment</label>
          <input id="w-building" name="buildingId" type="number" min="1" class="form-control" [(ngModel)]="buildingId" /></div>
        <div class="col-md-3"><label class="form-label" for="w-meter">Compteur</label>
          <input id="w-meter" name="meterRef" class="form-control" [(ngModel)]="meterRef" /></div>
        <div class="col-md-3"><label class="form-label" for="w-index">Index (m³)</label>
          <input id="w-index" name="indexM3" type="number" min="0" step="any" class="form-control" [(ngModel)]="indexM3" /></div>
        <div class="col-md-4"><label class="form-label" for="w-date">Relevé le</label>
          <input id="w-date" name="measuredAt" type="datetime-local" class="form-control" [(ngModel)]="measuredAt" /></div>
        <div class="col-md-3"><label class="form-label" for="w-source">Source</label>
          <select id="w-source" name="source" class="form-select" [(ngModel)]="source">
            @for (s of sources; track s) { <option [value]="s">{{ s }}</option> }
          </select></div>
        <div class="col-auto">
          <button cButton type="submit" color="primary" [disabled]="saving()">Créer</button>
        </div>
      </form>
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Relevés de consommation</strong>
        <div class="small text-body-secondary">GET /api/measurements via la Gateway</div>
      </div>
      <div class="d-flex flex-wrap gap-2">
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
            <th>Bâtiment</th><th>Compteur</th><th>Relevé le</th>
            <th class="text-end">Index (m³)</th><th class="text-end">Consommation (m³)</th>
            <th>Source</th><th>Statut</th>
          </tr>
        </thead>
        <tbody>
          @for (m of filtered(); track m.id) {
            <tr class="water-row">
              <td>#{{ m.buildingId }}</td>
              <td>{{ m.meterRef }}</td>
              <td>{{ m.measuredAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td class="text-end">{{ m.indexM3 | number:'1.0-3' }}</td>
              <td class="text-end fw-semibold">{{ m.consumptionM3 === null ? '-' : (m.consumptionM3 | number:'1.0-3') }}</td>
              <td class="small">{{ m.source }}</td>
              <td><c-badge [color]="statusColor(m.status)" textColor="white">{{ m.status }}</c-badge></td>
            </tr>
            <tr>
              <td colspan="7" class="pt-0">
                <div class="d-flex flex-wrap gap-1">
                  <button cButton size="sm" color="primary" variant="outline" (click)="open(m, 'correct')">Corriger</button>
                  <button cButton size="sm" color="info" variant="outline" (click)="open(m, 'history')">Historique</button>
                  <button cButton size="sm" color="danger" variant="outline" (click)="open(m, 'delete')">Supprimer</button>
                </div>
              </td>
            </tr>
            @if (panelId() === m.id) {
              <tr>
                <td colspan="7" class="bg-body-tertiary">
                  @switch (panel()) {
                    @case ('history') {
                      <strong>Corrections</strong>
                      @if (corrections(); as list) {
                        <ul class="my-2">
                          @for (c of list; track c.id) {
                            <li>
                              {{ c.correctedAt | date:'dd/MM/yyyy HH:mm' }} :
                              {{ c.oldIndexM3 | number:'1.0-3' }} → {{ c.newIndexM3 | number:'1.0-3' }} m³
                              <span class="text-body-secondary">({{ c.reason }})</span>
                            </li>
                          } @empty { <li>Aucune correction</li> }
                        </ul>
                      } @else { <div class="text-body-secondary">Chargement…</div> }
                      <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                    }
                    @case ('delete') {
                      <div class="d-flex flex-wrap gap-2 align-items-center">
                        <span>Supprimer définitivement ce relevé et ses corrections ?</span>
                        <button cButton size="sm" color="danger" [disabled]="saving()" (click)="remove(m)">Oui, supprimer</button>
                        <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                      </div>
                    }
                    @case ('correct') {
                      <form class="d-flex flex-wrap gap-2 align-items-center" (ngSubmit)="correct(m)">
                        <label for="p-index">Nouvel index (m³) :</label>
                        <input id="p-index" name="newIndex" type="number" min="0" step="any"
                               class="form-control form-control-sm" style="max-width: 9rem" [(ngModel)]="newIndex" />
                        <label for="p-reason">Motif :</label>
                        <input id="p-reason" name="reason" class="form-control form-control-sm"
                               style="max-width: 20rem" [(ngModel)]="reason" />
                        <button cButton type="submit" size="sm" color="primary" [disabled]="saving()">Valider</button>
                        <button cButton type="button" size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                      </form>
                    }
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr><td colspan="7" class="text-center text-body-secondary py-4">
              {{ loading() ? 'Chargement…' : 'Aucun relevé' }}
            </td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  </div>

  <div id="panel-bilans" role="tabpanel" aria-labelledby="tab-bilans" [hidden]="tab() !== 'bilans'">
    <app-conso-bilans />
  </div>
  <div id="panel-analyses" role="tabpanel" aria-labelledby="tab-analyses" [hidden]="tab() !== 'analyses'">
    <app-conso-analyses />
  </div>
  `,
  styles: `.water-row > td { border-bottom: 0; }`
})
export class ConsommationComponent implements OnInit {
  private service = inject(WaterService);

  tabs: { label: string; value: Tab }[] = [
    { label: 'Relevés', value: 'releves' },
    { label: 'Bilans', value: 'bilans' },
    { label: 'Analyses', value: 'analyses' }
  ];
  tab = signal<Tab>('releves');

  measurements = signal<Measurement[]>([]);
  loading = signal(false);
  error = signal('');
  message = signal('');
  filter = signal<MeasureStatus | 'ALL'>('ALL');

  // Formulaire
  sources = SOURCES;
  saving = signal(false);
  formError = signal('');
  buildingId = signal<number | null>(1);
  meterRef = signal('');
  indexM3 = signal<number | null>(null);
  measuredAt = signal(localNow());
  source = signal<MeasureSource>('MANUAL');

  // Panneau d'action sous une ligne
  panel = signal<RowPanel | null>(null);
  panelId = signal<number | null>(null);
  newIndex = signal<number | null>(null);
  reason = signal('');
  corrections = signal<Correction[] | null>(null);

  filters: { label: string; value: MeasureStatus | 'ALL' }[] = [
    { label: 'Tous', value: 'ALL' },
    { label: 'Valides', value: 'VALID' },
    { label: 'Corrigés', value: 'CORRECTED' },
    { label: 'Invalides', value: 'INVALID' }
  ];

  filtered = computed(() =>
    this.filter() === 'ALL' ? this.measurements() : this.measurements().filter(m => m.status === this.filter()));

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getMeasurements().subscribe({
      // les plus récents en premier
      next: data => {
        this.measurements.set(data.sort((a, b) => b.measuredAt.localeCompare(a.measuredAt)));
        this.loading.set(false);
      },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  create(): void {
    this.formError.set('');
    this.message.set('');
    const buildingId = this.buildingId();
    const meterRef = this.meterRef().trim();
    const indexM3 = this.indexM3();
    if (!buildingId || buildingId < 1) { this.formError.set('Indiquez un numéro de bâtiment.'); return; }
    if (!meterRef) { this.formError.set('Indiquez la référence du compteur.'); return; }
    if (indexM3 === null || indexM3 < 0) { this.formError.set('Indiquez un index positif.'); return; }
    if (!this.measuredAt()) { this.formError.set('Indiquez la date du relevé.'); return; }

    this.saving.set(true);
    this.service.createMeasurement({
      buildingId, meterRef, indexM3, measuredAt: this.measuredAt(), source: this.source()
    }).subscribe({
      next: m => {
        this.saving.set(false);
        this.indexM3.set(null);
        this.measuredAt.set(localNow());
        this.message.set(m.status === 'INVALID'
          ? 'Relevé enregistré mais INVALID : l\'index est plus petit que le précédent.'
          : `Relevé enregistré : ${m.consumptionM3} m³ consommés.`);
        this.load();
      },
      error: e => { this.saving.set(false); this.formError.set(describeError(e)); }
    });
  }

  // ----- Actions sur une ligne -----
  open(m: Measurement, panel: RowPanel): void {
    this.panel.set(panel);
    this.panelId.set(m.id);
    this.newIndex.set(m.indexM3);
    this.reason.set('');
    this.error.set('');
    this.message.set('');
    if (panel !== 'history') return;
    this.corrections.set(null);
    this.service.getCorrections(m.id).subscribe({
      next: c => { if (this.panelId() === m.id) this.corrections.set(c); },
      error: e => { this.closePanel(); this.error.set(describeError(e)); }
    });
  }

  closePanel(): void {
    this.panel.set(null);
    this.panelId.set(null);
  }

  correct(m: Measurement): void {
    const newIndex = this.newIndex();
    const reason = this.reason().trim();
    this.error.set('');
    if (newIndex === null || newIndex < 0 || !reason) {
      this.error.set('Indiquez un index positif et un motif.');
      return;
    }
    this.saving.set(true);
    this.service.correct(m.id, newIndex, reason).subscribe({
      next: () => this.actionDone('Relevé corrigé.'),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  remove(m: Measurement): void {
    this.error.set('');
    this.saving.set(true);
    this.service.deleteMeasurement(m.id).subscribe({
      next: () => this.actionDone('Relevé supprimé.'),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  private actionDone(message: string): void {
    this.saving.set(false);
    this.closePanel();
    this.message.set(message);
    this.load();
  }

  statusColor(s: MeasureStatus): string {
    return { VALID: 'success', CORRECTED: 'warning', INVALID: 'danger' }[s] ?? 'secondary';
  }
}
