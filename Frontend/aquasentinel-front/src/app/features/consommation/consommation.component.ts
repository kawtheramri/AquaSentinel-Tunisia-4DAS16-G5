import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { KeycloakAuthService } from '../../core/auth/keycloak-auth.service';
import { describeError } from '../fuites/leak.service';
import { localNow, WaterService } from './water.service';
import { Correction, LastIndex, Measurement, MeasurementInput, MeasureSource, MeasureStatus, SOURCES } from './water.model';
import { BilansComponent } from './bilans.component';
import { AnalysesComponent } from './analyses.component';
import { EvenementsComponent } from './evenements.component';

/** Panneau ouvert sous une ligne du tableau. */
type RowPanel = 'correct' | 'history' | 'delete';
type Tab = 'releves' | 'bilans' | 'analyses' | 'evenements';

@Component({
  selector: 'app-consommation',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective, BilansComponent, AnalysesComponent,
            EvenementsComponent],
  template: `
  <ul class="nav nav-tabs mb-4" role="tablist">
    @for (t of tabs(); track t.value) {
      <li class="nav-item" role="presentation">
        <button type="button" class="nav-link" role="tab" [id]="'tab-' + t.value"
                [class.active]="tab() === t.value" [attr.aria-selected]="tab() === t.value"
                [attr.aria-controls]="'panel-' + t.value" (click)="tab.set(t.value)">{{ t.label }}</button>
      </li>
    }
  </ul>

  <div id="panel-releves" role="tabpanel" aria-labelledby="tab-releves" [hidden]="tab() !== 'releves'">
  @if (canWrite()) {
  <c-card class="mb-4" id="water-form">
    <c-card-header><strong>{{ editing() ? 'Modifier le relevé' : 'Nouveau relevé' }}</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="save()">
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
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">{{ editing() ? 'Enregistrer' : 'Créer' }}</button>
          @if (editing()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="resetForm()">Annuler</button>
          } @else {
            <button cButton type="button" color="info" variant="outline" (click)="showLastIndex()">Dernier index</button>
          }
        </div>
      </form>
      @if (lastIndex(); as last) {
        <div class="small text-body-secondary mt-2">
          Dernier index de {{ last.meterRef }} : {{ last.indexM3 | number:'1.0-3' }} m³
          le {{ last.measuredAt | date:'dd/MM/yyyy HH:mm' }}
        </div>
      }
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
    </c-card-body>
  </c-card>
  } @else {
    <div class="alert alert-info">Lecture seule : il faut le rôle ADMIN ou GESTIONNAIRE pour modifier les relevés.</div>
  }

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Relevés de consommation</strong>
        <div class="small text-body-secondary">Historique des relevés par bâtiment et par compteur</div>
      </div>
      <div class="d-flex flex-wrap gap-2">
        <input type="number" min="1" class="form-control form-control-sm" style="width: 8rem" placeholder="Bâtiment"
               aria-label="Filtrer par bâtiment" id="w-filter" [ngModel]="building()" (ngModelChange)="building.set($event); load()" />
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
                  @if (canWrite()) {
                    <button cButton size="sm" color="warning" variant="outline" (click)="open(m, 'correct')">Corriger</button>
                  }
                  <!-- un relevé INVALID se répare avec une correction -->
                  @if (canWrite() && m.status !== 'INVALID') {
                    <button cButton size="sm" color="primary" variant="outline" (click)="edit(m)">Modifier</button>
                  }
                  <button cButton size="sm" color="info" variant="outline" (click)="open(m, 'history')">Historique</button>
                  @if (canWrite()) {
                    <button cButton size="sm" color="danger" variant="outline" (click)="open(m, 'delete')">Supprimer</button>
                  }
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
  <!-- @if : les événements sont rechargés à chaque ouverture de l'onglet -->
  @if (tab() === 'evenements') {
    <div id="panel-evenements" role="tabpanel" aria-labelledby="tab-evenements"><app-conso-evenements /></div>
  }
  `,
  styles: `.water-row > td { border-bottom: 0; }`
})
export class ConsommationComponent implements OnInit {
  private service = inject(WaterService);
  private auth = inject(KeycloakAuthService);
  canWrite = this.service.canWrite;

  tabs = computed(() => {
    const list: { label: string; value: Tab }[] = [
      { label: 'Relevés', value: 'releves' },
      { label: 'Bilans', value: 'bilans' },
      { label: 'Analyses', value: 'analyses' }
    ];
    if (this.auth.isAdmin()) {
      list.push({ label: 'Événements', value: 'evenements' });
    }
    return list;
  });
  tab = signal<Tab>('releves');

  measurements = signal<Measurement[]>([]);
  loading = signal(false);
  error = signal('');
  message = signal('');
  filter = signal<MeasureStatus | 'ALL'>('ALL');
  building = signal<number | null>(null);

  // Formulaire créer / modifier
  editing = signal<Measurement | null>(null);
  lastIndex = signal<LastIndex | null>(null);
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
    this.service.getMeasurements(this.building()).subscribe({
      // les plus récents en premier
      next: data => {
        this.measurements.set(data.sort((a, b) => b.measuredAt.localeCompare(a.measuredAt)));
        this.loading.set(false);
      },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  // ----- Créer et modifier -----
  edit(m: Measurement): void {
    this.editing.set(m);
    this.buildingId.set(m.buildingId);
    this.meterRef.set(m.meterRef);
    this.indexM3.set(m.indexM3);
    this.measuredAt.set(m.measuredAt.slice(0, 16));
    this.source.set(m.source);
    this.formError.set('');
    this.lastIndex.set(null);
    document.getElementById('water-form')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }

  resetForm(): void {
    this.editing.set(null);
    this.indexM3.set(null);
    this.measuredAt.set(localNow());
    this.source.set('MANUAL');
    this.formError.set('');
    this.lastIndex.set(null);
  }

  showLastIndex(): void {
    const meterRef = this.meterRef().trim();
    this.lastIndex.set(null);
    this.formError.set('');
    if (!meterRef) { this.formError.set('Indiquez la référence du compteur.'); return; }
    this.service.lastIndex(meterRef).subscribe({
      next: r => this.lastIndex.set(r),
      error: e => this.formError.set(describeError(e))
    });
  }

  save(): void {
    this.formError.set('');
    this.message.set('');
    const editing = this.editing();
    const buildingId = this.buildingId();
    const meterRef = this.meterRef().trim();
    const indexM3 = this.indexM3();
    if (!buildingId || buildingId < 1) { this.formError.set('Indiquez un numéro de bâtiment.'); return; }
    if (!meterRef) { this.formError.set('Indiquez la référence du compteur.'); return; }
    if (indexM3 === null || indexM3 < 0) { this.formError.set('Indiquez un index positif.'); return; }
    if (!this.measuredAt()) { this.formError.set('Indiquez la date du relevé.'); return; }

    this.saving.set(true);
    // date non modifiée : on garde celle du backend, avec les secondes
    const sameDate = editing?.measuredAt.slice(0, 16) === this.measuredAt();
    const input: MeasurementInput = {
      buildingId, meterRef, indexM3, source: this.source(),
      measuredAt: editing && sameDate ? editing.measuredAt : this.measuredAt(),
      recordedBy: editing?.recordedBy
    };
    (editing ? this.service.updateMeasurement(editing.id, input) : this.service.createMeasurement(input)).subscribe({
      next: m => {
        this.saving.set(false);
        this.resetForm();
        this.message.set(m.status === 'INVALID'
          ? 'Relevé enregistré mais INVALID : l\'index est plus petit que le précédent.'
          : `Relevé ${editing ? 'modifié' : 'enregistré'} : ${m.consumptionM3} m³ consommés.`);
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
      next: () => {
        if (this.editing()?.id === m.id) this.resetForm();
        this.actionDone('Relevé supprimé.');
      },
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
