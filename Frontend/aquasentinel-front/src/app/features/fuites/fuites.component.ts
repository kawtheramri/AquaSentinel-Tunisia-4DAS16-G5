import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, LeakService } from './leak.service';
import {
  DETECTION_METHODS, DetectionMethod, Leak, LeakHistory, LeakInput, LeakStatus, RiskLevel
} from './leak.model';
import { AnalysesComponent } from './analyses.component';
import { ReglesComponent } from './regles.component';

/** Panneau ouvert sous une ligne du tableau. */
type RowPanel = 'verify' | 'false-positive' | 'delete' | 'history';
type Tab = 'fuites' | 'analyses' | 'regles';

@Component({
  selector: 'app-fuites',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective, AnalysesComponent, ReglesComponent],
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

  <!-- [hidden] et non @if : chaque onglet garde sa saisie et ses résultats -->
  <div id="panel-fuites" role="tabpanel" aria-labelledby="tab-fuites" [hidden]="tab() !== 'fuites'">
  <c-card class="mb-4" id="leak-form">
    <c-card-header><strong>{{ editing() ? 'Modifier la fuite' : 'Nouvelle fuite' }}</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="save()">
        <div class="col-md-2"><label class="form-label" for="f-building">Bâtiment</label>
          <input id="f-building" name="buildingId" type="number" min="1" class="form-control" [(ngModel)]="buildingId" /></div>
        <div class="col-md-2"><label class="form-label" for="f-measurement">Relevé (unique)</label>
          <input id="f-measurement" name="measurementId" class="form-control" [disabled]="!!editing()" [(ngModel)]="measurementId" /></div>
        <div class="col-md-3"><label class="form-label" for="f-method">Méthode</label>
          <select id="f-method" name="method" class="form-select" [(ngModel)]="method">
            @for (m of methods; track m) { <option [value]="m">{{ m }}</option> }
          </select></div>
        <div class="col-md-2"><label class="form-label" for="f-measured">Mesuré (m³/j)</label>
          <input id="f-measured" name="measuredValue" type="number" min="0" step="any" class="form-control" [(ngModel)]="measuredValue" /></div>
        <div class="col-md-2"><label class="form-label" for="f-expected">Attendu (m³/j)</label>
          <input id="f-expected" name="expectedValue" type="number" min="0" step="any" class="form-control" [(ngModel)]="expectedValue" /></div>
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">{{ editing() ? 'Enregistrer' : 'Créer' }}</button>
          @if (editing()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="resetForm()">Annuler</button>
          }
        </div>
      </form>
      @if (editing() && editing()?.status !== 'NEW') {
        <div class="small text-body-secondary mt-2">
          Enregistrer recalcule le risque et remet la fuite au statut NEW.
        </div>
      }
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Détection des fuites</strong>
        <div class="small text-body-secondary">Fuites détectées, niveau de risque et pertes estimées</div>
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
            <th>Bâtiment</th><th>Détectée le</th><th>Méthode</th>
            <th class="text-end">Mesuré</th><th class="text-end">Attendu</th>
            <th class="text-end">Perte (m³/j)</th><th>Risque</th><th>Statut</th>
          </tr>
        </thead>
        <tbody>
          @for (l of filtered(); track l.id) {
            <tr class="leak-row">
              <td>#{{ l.buildingId }}</td>
              <td>{{ l.detectedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td class="small">{{ l.method ?? '—' }}</td>
              <td class="text-end">{{ l.measuredValue | number:'1.0-2' }}</td>
              <td class="text-end">{{ l.expectedValue | number:'1.0-2' }}</td>
              <td class="text-end fw-semibold">{{ l.estimatedLossM3Day | number:'1.0-2' }}</td>
              <td><c-badge [color]="riskColor(l.riskLevel)">{{ l.riskLevel }}</c-badge></td>
              <td><c-badge [color]="statusColor(l.status)" textColor="white">{{ l.status }}</c-badge></td>
            </tr>
            <tr>
              <td colspan="8" class="pt-0">
                <div class="d-flex flex-wrap gap-1">
                  <button cButton size="sm" color="secondary" variant="outline"
                          (click)="recheck(l)" title="S1 : contre-vérifier avec Water">Revérifier</button>
                  @if (l.status === 'NEW') {
                    <button cButton size="sm" color="danger"
                            (click)="confirm(l)" title="Confirmer la fuite">Confirmer</button>
                    <button cButton size="sm" color="success" variant="outline"
                            (click)="open(l, 'verify')">Vérifier</button>
                  }
                  @if (l.status === 'NEW' || l.status === 'VERIFIED') {
                    <button cButton size="sm" color="warning" variant="outline"
                            (click)="open(l, 'false-positive')">Fausse alerte</button>
                  }
                  <button cButton size="sm" color="info" variant="outline"
                          (click)="open(l, 'history')">Historique</button>
                  @if (l.status !== 'RESOLVED') {
                    <button cButton size="sm" color="primary" variant="outline" (click)="edit(l)">Modifier</button>
                  }
                  <button cButton size="sm" color="danger" variant="outline"
                          (click)="open(l, 'delete')">Supprimer</button>
                </div>
              </td>
            </tr>
            @if (panelLeakId() === l.id) {
              <tr>
                <td colspan="8" class="bg-body-tertiary">
                  @switch (panel()) {
                    @case ('history') {
                      <strong>Historique</strong>
                      @if (history(); as h) {
                        <ul class="my-2">
                          @for (e of h; track e.id) {
                            <li>
                              {{ e.changedAt | date:'dd/MM/yyyy HH:mm' }} :
                              {{ e.oldStatus ? e.oldStatus + ' → ' : '' }}{{ e.newStatus }}
                              @if (e.reason) { <span class="text-body-secondary">({{ e.reason }})</span> }
                            </li>
                          } @empty { <li>Aucun changement enregistré</li> }
                        </ul>
                      } @else { <div class="text-body-secondary">Chargement…</div> }
                      <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                    }
                    @case ('delete') {
                      <div class="d-flex flex-wrap gap-2 align-items-center">
                        <span>Supprimer définitivement cette fuite et son historique ?</span>
                        <button cButton size="sm" color="danger" [disabled]="saving()" (click)="remove(l)">Oui, supprimer</button>
                        <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                      </div>
                    }
                    @default {
                      <form class="d-flex flex-wrap gap-2 align-items-center" (ngSubmit)="decide(l)">
                        <label for="p-comment">{{ panel() === 'verify' ? 'Vérifier' : 'Fausse alerte' }}, commentaire :</label>
                        <input id="p-comment" name="comment" class="form-control form-control-sm"
                               style="max-width: 24rem" [(ngModel)]="comment" />
                        <button cButton type="submit" size="sm" color="primary" [disabled]="saving()">Valider</button>
                        <button cButton type="button" size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                      </form>
                    }
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr><td colspan="8" class="text-center text-body-secondary py-4">
              {{ loading() ? 'Chargement…' : 'Aucune fuite' }}
            </td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  </div>

  <div id="panel-analyses" role="tabpanel" aria-labelledby="tab-analyses" [hidden]="tab() !== 'analyses'">
    <app-fuites-analyses />
  </div>
  <div id="panel-regles" role="tabpanel" aria-labelledby="tab-regles" [hidden]="tab() !== 'regles'">
    <app-fuites-regles />
  </div>
  `,
  styles: `.leak-row > td { border-bottom: 0; }`
})
export class FuitesComponent implements OnInit {
  private service = inject(LeakService);
  private readonly verifiedBy = '1'; // pas encore de connexion : utilisateur 1

  tabs: { label: string; value: Tab }[] = [
    { label: 'Fuites', value: 'fuites' },
    { label: 'Analyses', value: 'analyses' },
    { label: 'Règles de détection', value: 'regles' }
  ];
  tab = signal<Tab>('fuites');

  leaks = signal<Leak[]>([]);
  loading = signal(false);
  error = signal('');
  message = signal('');
  filter = signal<LeakStatus | 'ALL'>('ALL');

  // Formulaire créer / modifier
  methods = DETECTION_METHODS;
  editing = signal<Leak | null>(null);
  saving = signal(false);
  formError = signal('');
  buildingId = signal<number | null>(1);
  measurementId = signal('');
  method = signal<DetectionMethod>('NIGHT_FLOW');
  measuredValue = signal<number | null>(null);
  expectedValue = signal<number | null>(null);

  // Panneau d'action sous une ligne
  panel = signal<RowPanel | null>(null);
  panelLeakId = signal<string | null>(null);
  comment = signal('');
  history = signal<LeakHistory[] | null>(null);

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
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  // ----- Créer et modifier -----
  edit(l: Leak): void {
    this.editing.set(l);
    this.buildingId.set(l.buildingId);
    this.measurementId.set(l.measurementId ?? '');
    this.method.set(l.method ?? 'NIGHT_FLOW');
    this.measuredValue.set(l.measuredValue ?? null);
    this.expectedValue.set(l.expectedValue ?? null);
    this.formError.set('');
    document.getElementById('leak-form')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }

  resetForm(): void {
    this.editing.set(null);
    this.buildingId.set(1);
    this.measurementId.set('');
    this.method.set('NIGHT_FLOW');
    this.measuredValue.set(null);
    this.expectedValue.set(null);
    this.formError.set('');
  }

  save(): void {
    this.formError.set('');
    this.message.set('');
    const editing = this.editing();
    const buildingId = this.buildingId();
    const measurementId = this.measurementId().trim();
    const measuredValue = this.measuredValue();
    const expectedValue = this.expectedValue();
    if (!buildingId || buildingId < 1) { this.formError.set('Indiquez un numéro de bâtiment.'); return; }
    if (!editing && !measurementId) { this.formError.set('Indiquez un identifiant de relevé.'); return; }
    if (measuredValue === null || expectedValue === null || measuredValue < 0 || expectedValue < 0) {
      this.formError.set('Indiquez des valeurs mesurée et attendue positives.');
      return;
    }
    const input: LeakInput = {
      buildingId, method: this.method(), measuredValue, expectedValue,
      measurementId: measurementId || undefined,
      isSimulated: editing?.isSimulated ?? false
    };
    this.saving.set(true);
    (editing ? this.service.update(editing.id, input) : this.service.create(input)).subscribe({
      next: l => {
        this.saving.set(false);
        this.resetForm();
        this.message.set(`Fuite ${editing ? 'modifiée' : 'créée'} : risque ${l.riskLevel}.`);
        this.load();
      },
      error: e => { this.saving.set(false); this.formError.set(describeError(e)); }
    });
  }

  // ----- Actions sur une ligne -----
  open(l: Leak, panel: RowPanel): void {
    this.panel.set(panel);
    this.panelLeakId.set(l.id);
    this.comment.set('');
    this.error.set('');
    this.message.set('');
    if (panel !== 'history') return;
    this.history.set(null);
    this.service.history(l.id).subscribe({
      // une réponse tardive ne doit pas remplir le panneau d'une autre fuite
      next: h => { if (this.panelLeakId() === l.id) this.history.set(h); },
      error: e => { this.closePanel(); this.error.set(describeError(e)); }
    });
  }

  closePanel(): void {
    this.panel.set(null);
    this.panelLeakId.set(null);
  }

  decide(l: Leak): void {
    const verify = this.panel() === 'verify';
    const comment = this.comment().trim();
    this.error.set('');
    this.saving.set(true);
    (verify
      ? this.service.verify(l.id, this.verifiedBy, comment)
      : this.service.falsePositive(l.id, this.verifiedBy, comment)
    ).subscribe({
      next: () => this.actionDone(verify ? 'Fuite vérifiée.' : 'Fuite marquée comme fausse alerte.'),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  remove(l: Leak): void {
    this.error.set('');
    this.saving.set(true);
    this.service.delete(l.id).subscribe({
      next: () => {
        if (this.editing()?.id === l.id) this.resetForm();
        this.actionDone('Fuite supprimée.');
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
