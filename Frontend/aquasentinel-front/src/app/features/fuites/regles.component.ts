import { Component, inject, OnInit, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, LeakService } from './leak.service';
import { DETECTION_METHODS, DetectionMethod, DetectionRule, DetectionRuleInput } from './leak.model';

@Component({
  selector: 'app-fuites-regles',
  standalone: true,
  imports: [FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Règles de détection</strong>
        <div class="small text-body-secondary">Seuils et méthodes utilisés pour détecter les fuites</div>
      </div>
      <button cButton size="sm" color="info" (click)="load()" aria-label="Actualiser les règles">↻</button>
    </c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end mb-4" (ngSubmit)="save()">
        <div class="col-md-3"><label class="form-label" for="r-method">Méthode</label>
          <select id="r-method" name="method" class="form-select" [(ngModel)]="method">
            @for (m of methods; track m) { <option [value]="m">{{ m }}</option> }
          </select></div>
        <div class="col-md-3"><label class="form-label" for="r-type">Type de bâtiment</label>
          <select id="r-type" name="buildingType" class="form-select" [(ngModel)]="buildingType">
            @for (t of buildingTypes; track t) { <option [value]="t">{{ t === 'ALL' ? 'Tous (ALL)' : t }}</option> }
          </select></div>
        <div class="col-md-2"><label class="form-label" for="r-threshold">Seuil (%)</label>
          <input id="r-threshold" name="thresholdPct" type="number" min="0" step="any" class="form-control" [(ngModel)]="thresholdPct" /></div>
        <div class="col-md-2"><label class="form-label" for="r-duration">Durée min. (h)</label>
          <input id="r-duration" name="minDurationHours" type="number" min="0" step="1" class="form-control" [(ngModel)]="minDurationHours" /></div>
        <div class="col-md-2 form-check ms-2 mb-2">
          <input id="r-active" name="active" type="checkbox" class="form-check-input" [(ngModel)]="active" />
          <label class="form-check-label" for="r-active">Active</label></div>
        @if (method() === 'NIGHT_FLOW') {
          <div class="col-md-3"><label class="form-label" for="r-start">Début de nuit</label>
            <input id="r-start" name="nightStart" type="time" class="form-control" [(ngModel)]="nightStart" /></div>
          <div class="col-md-3"><label class="form-label" for="r-end">Fin de nuit</label>
            <input id="r-end" name="nightEnd" type="time" class="form-control" [(ngModel)]="nightEnd" /></div>
        }
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">
            {{ editingId() ? 'Enregistrer la règle' : 'Ajouter la règle' }}</button>
          @if (editingId()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="reset()">Annuler</button>
          }
        </div>
      </form>

      @if (error()) { <div class="alert alert-danger" role="alert">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success" role="status">{{ message() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead><tr>
          <th>Méthode</th><th>Type</th><th class="text-end">Seuil (%)</th><th>Nuit</th>
          <th class="text-end">Durée min. (h)</th><th>État</th><th>Actions</th>
        </tr></thead>
        <tbody>
          @for (r of rules(); track r.id) {
            <tr [class.table-active]="r.id === editingId()">
              <td class="small">{{ r.method }}</td>
              <td>{{ r.buildingType }}</td>
              <td class="text-end">{{ r.thresholdPct }}</td>
              <td>{{ r.nightStart && r.nightEnd ? r.nightStart.slice(0, 5) + ' à ' + r.nightEnd.slice(0, 5) : '—' }}</td>
              <td class="text-end">{{ r.minDurationHours ?? '—' }}</td>
              <td><c-badge [color]="r.active ? 'success' : 'secondary'">{{ r.active ? 'Active' : 'Inactive' }}</c-badge></td>
              <td>
                <div class="d-flex gap-1">
                  @if (deletingId() === r.id) {
                    <button cButton size="sm" color="danger" (click)="remove(r)">Confirmer la suppression</button>
                    <button cButton size="sm" color="secondary" variant="outline" (click)="deletingId.set(null)">Annuler</button>
                  } @else {
                    <button cButton size="sm" color="primary" variant="outline" (click)="edit(r)">Modifier</button>
                    <button cButton size="sm" color="danger" variant="outline" (click)="deletingId.set(r.id)">Supprimer</button>
                  }
                </div>
              </td>
            </tr>
          } @empty {
            <tr><td colspan="7" class="text-center text-body-secondary py-4">
              {{ loading() ? 'Chargement…' : 'Aucune règle' }}</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `
})
export class ReglesComponent implements OnInit {
  private service = inject(LeakService);

  methods = DETECTION_METHODS;
  buildingTypes = ['ALL', 'HOUSE', 'APARTMENT_BUILDING', 'HOTEL', 'OFFICE', 'FACTORY', 'PUBLIC_BUILDING'];

  rules = signal<DetectionRule[]>([]);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');
  editingId = signal<string | null>(null);
  deletingId = signal<string | null>(null);

  method = signal<DetectionMethod>('NIGHT_FLOW');
  buildingType = signal('ALL');
  thresholdPct = signal<number | null>(30);
  minDurationHours = signal<number | null>(2);
  nightStart = signal('00:00');
  nightEnd = signal('05:00');
  active = signal(true);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getRules().subscribe({
      next: data => { this.rules.set(data); this.loading.set(false); },
      error: e => { this.error.set(describeError(e)); this.loading.set(false); }
    });
  }

  edit(r: DetectionRule): void {
    this.editingId.set(r.id);
    this.method.set(r.method);
    this.buildingType.set(r.buildingType);
    this.thresholdPct.set(r.thresholdPct);
    this.minDurationHours.set(r.minDurationHours);
    this.nightStart.set(r.nightStart?.slice(0, 5) ?? '00:00');
    this.nightEnd.set(r.nightEnd?.slice(0, 5) ?? '05:00');
    this.active.set(r.active);
    this.error.set('');
    this.message.set('');
  }

  reset(): void {
    this.editingId.set(null);
    this.method.set('NIGHT_FLOW');
    this.buildingType.set('ALL');
    this.thresholdPct.set(30);
    this.minDurationHours.set(2);
    this.nightStart.set('00:00');
    this.nightEnd.set('05:00');
    this.active.set(true);
  }

  save(): void {
    this.error.set('');
    this.message.set('');
    const thresholdPct = this.thresholdPct();
    const night = this.method() === 'NIGHT_FLOW';
    if (thresholdPct === null || thresholdPct < 0) { this.error.set('Indiquez un seuil positif.'); return; }
    if (night && (!this.nightStart() || !this.nightEnd())) {
      this.error.set('Indiquez le début et la fin de nuit.');
      return;
    }
    const rule: DetectionRuleInput = {
      method: this.method(),
      buildingType: this.buildingType(),
      thresholdPct,
      nightStart: night ? this.nightStart() : null,
      nightEnd: night ? this.nightEnd() : null,
      minDurationHours: this.minDurationHours(),
      active: this.active()
    };
    const id = this.editingId();
    this.saving.set(true);
    (id ? this.service.updateRule(id, rule) : this.service.createRule(rule)).subscribe({
      next: () => {
        this.saving.set(false);
        this.message.set(id ? 'Règle modifiée.' : 'Règle ajoutée.');
        this.reset();
        this.load();
      },
      error: (e: HttpErrorResponse) => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  remove(r: DetectionRule): void {
    this.error.set('');
    this.message.set('');
    this.service.deleteRule(r.id).subscribe({
      next: () => {
        this.deletingId.set(null);
        if (this.editingId() === r.id) this.reset();
        this.message.set('Règle supprimée.');
        this.load();
      },
      error: e => this.error.set(describeError(e))
    });
  }
}
