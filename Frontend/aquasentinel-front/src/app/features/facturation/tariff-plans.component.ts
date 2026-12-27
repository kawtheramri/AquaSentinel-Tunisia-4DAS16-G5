import { Component, inject, OnInit, output, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import {
  BadgeComponent,
  ButtonDirective,
  CardBodyComponent,
  CardComponent,
  CardHeaderComponent,
  TableDirective
} from '@coreui/angular';

interface Tier {
  tierOrder: number;
  fromM3: number;
  toM3: number | null;
  pricePerM3: number;
}

interface TariffPlan {
  id?: number;
  category: 'DOMESTIC' | 'COMMERCIAL' | 'INDUSTRIAL' | 'HOTEL';
  fixedFee: number;
  surchargeRate: number;
  taxRate: number;
  validFrom: string;
  active: boolean;
  tiers: Tier[];
}

function emptyPlan(): TariffPlan {
  return {
    category: 'DOMESTIC', fixedFee: 5, surchargeRate: 0.2, taxRate: 0.19,
    validFrom: new Date().toISOString().substring(0, 10), active: true,
    tiers: [
      { tierOrder: 1, fromM3: 0, toM3: 20, pricePerM3: 0.5 },
      { tierOrder: 2, fromM3: 20, toM3: 40, pricePerM3: 0.8 },
      { tierOrder: 3, fromM3: 40, toM3: null, pricePerM3: 1.2 }
    ]
  };
}

/** CRUD des plans tarifaires, via la Gateway. */
@Component({
  selector: 'app-tariff-plans',
  standalone: true,
  imports: [
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, BadgeComponent, ButtonDirective
  ],
  template: `
  <c-card class="mb-4">
    <c-card-header><strong>{{ form().id ? 'Modifier le plan ' + form().id : 'Nouveau plan tarifaire' }}</strong></c-card-header>
    <c-card-body>
      <div class="row g-3">
        <div class="col-md-2">
          <label class="form-label" for="category">Catégorie</label>
          <select id="category" class="form-select" (change)="set('category', $any($event.target).value)">
            @for (c of categories; track c) { <option [value]="c" [selected]="c === form().category">{{ c }}</option> }
          </select>
        </div>
        <div class="col-md-2">
          <label class="form-label" for="fee">Frais fixes (TND)</label>
          <input id="fee" type="number" min="0" step="0.001" class="form-control" [value]="form().fixedFee"
                 (input)="set('fixedFee', +$any($event.target).value)" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="surcharge">Surtaxe (0.2 = 20 %)</label>
          <input id="surcharge" type="number" min="0" max="1" step="0.01" class="form-control" [value]="form().surchargeRate"
                 (input)="set('surchargeRate', +$any($event.target).value)" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="tax">Taxe (0.19 = 19 %)</label>
          <input id="tax" type="number" min="0" max="1" step="0.01" class="form-control" [value]="form().taxRate"
                 (input)="set('taxRate', +$any($event.target).value)" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="from">Valable depuis</label>
          <input id="from" type="date" class="form-control" [value]="form().validFrom"
                 (input)="set('validFrom', $any($event.target).value)" />
        </div>
        <div class="col-md-2 form-check mt-5">
          <input id="active" type="checkbox" class="form-check-input" [checked]="form().active"
                 (change)="set('active', $any($event.target).checked)" />
          <label class="form-check-label" for="active">Actif</label>
        </div>
      </div>

      @if (!form().id) {
        <div class="row g-3 mt-1">
          @for (t of form().tiers; track t.tierOrder) {
            <div class="col-md-4">
              <label class="form-label">
                Prix/m³ tranche {{ t.tierOrder }} ({{ t.fromM3 }} à {{ t.toM3 ?? '∞' }} m³)
              </label>
              <input type="number" min="0" step="0.001" class="form-control" [value]="t.pricePerM3"
                     (input)="setPrice(t.tierOrder, +$any($event.target).value)" />
            </div>
          }
        </div>
      } @else {
        <div class="small text-body-secondary mt-2">Les tranches ne sont pas modifiables après la création.</div>
      }

      <div class="mt-3 d-flex gap-2">
        <button cButton color="primary" (click)="save()">{{ form().id ? 'Enregistrer' : 'Créer' }}</button>
        @if (form().id) { <button cButton color="secondary" (click)="reset()">Annuler</button> }
      </div>
      @if (error()) { <div class="alert alert-danger mt-3 mb-0">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success mt-3 mb-0">{{ message() }}</div> }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header><strong>Plans tarifaires</strong></c-card-header>
    <c-card-body>
      <table cTable hover align="middle" responsive>
        <thead>
          <tr><th>ID</th><th>Catégorie</th><th>Frais fixes</th><th>Surtaxe</th><th>Taxe</th><th>Depuis</th><th>État</th><th>Actions</th></tr>
        </thead>
        <tbody>
          @for (p of plans(); track p.id) {
            <tr>
              <td>{{ p.id }}</td>
              <td>{{ p.category }}</td>
              <td>{{ p.fixedFee }}</td>
              <td>{{ p.surchargeRate }}</td>
              <td>{{ p.taxRate }}</td>
              <td>{{ p.validFrom }}</td>
              <td><c-badge [color]="p.active ? 'success' : 'secondary'">{{ p.active ? 'Actif' : 'Inactif' }}</c-badge></td>
              <td>
                <button cButton size="sm" color="info" class="me-1" (click)="edit(p)">Modifier</button>
                <button cButton size="sm" color="danger" (click)="remove(p)">{{ confirmId() === p.id ? 'Confirmer ?' : 'Supprimer' }}</button>
              </td>
            </tr>
          } @empty {
            <tr><td colspan="8" class="text-center text-body-secondary py-4">Aucun plan</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `
})
export class TariffPlansComponent implements OnInit {
  private http = inject(HttpClient);
  private readonly url = '/api/tariff-plans';

  changed = output<void>();
  categories = ['DOMESTIC', 'COMMERCIAL', 'INDUSTRIAL', 'HOTEL'];
  plans = signal<TariffPlan[]>([]);
  form = signal<TariffPlan>(emptyPlan());
  confirmId = signal<number | null>(null);
  error = signal('');
  message = signal('');

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.http.get<TariffPlan[]>(this.url).subscribe({
      next: data => this.plans.set(data),
      error: e => this.fail(e)
    });
  }

  set<K extends keyof TariffPlan>(key: K, value: TariffPlan[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  setPrice(order: number, price: number): void {
    this.form.update(f => ({
      ...f, tiers: f.tiers.map(t => t.tierOrder === order ? { ...t, pricePerM3: price } : t)
    }));
  }

  edit(plan: TariffPlan): void {
    this.clear();
    this.form.set({ ...plan });
  }

  reset(): void {
    this.form.set(emptyPlan());
  }

  save(): void {
    this.clear();
    const plan = this.form();
    if (!plan.validFrom || plan.fixedFee < 0 || plan.surchargeRate < 0 || plan.surchargeRate > 1
        || plan.taxRate < 0 || plan.taxRate > 1 || plan.tiers.some(t => t.pricePerM3 <= 0)) {
      this.error.set('Vérifiez la date, les frais, les taux (entre 0 et 1) et les prix (> 0).');
      return;
    }
    const request = plan.id
      ? this.http.put<TariffPlan>(`${this.url}/${plan.id}`, plan)
      : this.http.post<TariffPlan>(this.url, plan);
    request.subscribe({
      next: () => {
        this.message.set(plan.id ? 'Plan modifié' : 'Plan créé');
        this.reset();
        this.load();
        this.changed.emit();
      },
      error: e => this.fail(e)
    });
  }

  remove(plan: TariffPlan): void {
    this.clear();
    if (this.confirmId() !== plan.id) {
      this.confirmId.set(plan.id!);
      return;
    }
    this.confirmId.set(null);
    this.http.delete<void>(`${this.url}/${plan.id}`).subscribe({
      next: () => {
        this.message.set('Plan supprimé');
        this.load();
        this.changed.emit();
      },
      error: e => this.error.set(`Suppression impossible (${e.status}) : ce plan est peut-être utilisé par une facture.`)
    });
  }

  private clear(): void {
    this.error.set('');
    this.message.set('');
  }

  private fail(e: HttpErrorResponse): void {
    this.error.set(e.error?.error ?? e.error?.message ?? `Erreur ${e.status} via la Gateway`);
  }
}
