import { Component, inject, signal } from '@angular/core';
import { DecimalPipe, KeyValuePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, LeakService } from './leak.service';
import { Diagnostic, Drift, Priorities, RepairOrReplace, Sources } from './leak.model';

type Analysis = 'priorities' | 'diagnostic' | 'drift' | 'repair';

@Component({
  selector: 'app-fuites-analyses',
  standalone: true,
  imports: [DecimalPipe, KeyValuePipe, FormsModule, CardComponent, CardHeaderComponent,
            CardBodyComponent, TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header>
      <strong>Analyses</strong>
      <div class="small text-body-secondary">Croise les fuites avec les autres microservices</div>
    </c-card-header>
    <c-card-body>
      <div class="d-flex flex-wrap gap-2 align-items-end mb-3">
        <div>
          <label class="form-label" for="an-building">Bâtiment</label>
          <input id="an-building" type="number" min="1" class="form-control" style="width: 8rem"
                 [(ngModel)]="buildingId" />
        </div>
        <div>
          <label class="form-label" for="an-days">Jours (dérive)</label>
          <input id="an-days" type="number" min="1" class="form-control" style="width: 8rem"
                 [(ngModel)]="days" />
        </div>
        @for (b of buttons; track b.kind) {
          <button cButton color="primary" variant="outline" [active]="current() === b.kind"
                  [disabled]="loading()" (click)="run(b.kind)">{{ b.label }}</button>
        }
      </div>

      @if (loading()) { <div class="text-body-secondary">Analyse en cours…</div> }
      @if (error()) { <div class="alert alert-warning mb-3" role="alert">{{ error() }}</div> }

      @if (priorities(); as p) {
        <table cTable hover align="middle" responsive>
          <thead><tr>
            <th>Bâtiment</th><th>Type</th><th>Ville</th><th class="text-end">Fuites ouvertes</th>
            <th class="text-end">Perte (m³/j)</th><th class="text-end">Perte (%)</th><th>Priorité</th>
          </tr></thead>
          <tbody>
            @for (e of p.ranking; track e.buildingId) {
              <tr [class.table-active]="e.buildingId === buildingId()">
                <td>#{{ e.buildingId }} {{ e.name }}</td><td>{{ e.type }}</td><td>{{ e.city }}</td>
                <td class="text-end">{{ e.openLeaks }}</td>
                <td class="text-end">{{ e.lossM3Day | number:'1.0-2' }}</td>
                <td class="text-end">{{ e.lossPct === null ? '—' : (e.lossPct | number:'1.0-1') }}</td>
                <td><c-badge [color]="priorityColor(e.priority)">{{ e.priority }}</c-badge></td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="text-center text-body-secondary py-3">Aucun bâtiment</td></tr>
            }
          </tbody>
        </table>
      }

      @if (diagnostic(); as d) {
        <h6>Bâtiment #{{ d.buildingId }} {{ d.buildingName }} : {{ d.verdict }}</h6>
        <p>{{ d.recommendation }}</p>
        <ul class="mb-2">
          <li>Fuites ouvertes : {{ d.openLeaks }}, dont {{ d.overdueLeaks }} en retard</li>
          <li>Perte : {{ d.lossM3Day | number:'1.0-2' }} m³/j
            @if (d.lossPctOfBaseline !== null) { ({{ d.lossPctOfBaseline | number:'1.0-1' }} % de la référence) }</li>
          <li>Dérive : {{ d.driftVerdict }}
            @if (d.driftVariationPct !== null) { ({{ d.driftVariationPct | number:'1.0-1' }} %) }</li>
          <li>Interventions actives : {{ d.activeInterventions }}</li>
        </ul>
      }

      @if (drift(); as d) {
        <h6>Bâtiment #{{ d.buildingId }} : {{ d.verdict }}</h6>
        <ul class="mb-2">
          <li>Consommation récente : {{ d.recentDailyM3 === null ? '—' : (d.recentDailyM3 | number:'1.0-2') }} m³/j</li>
          <li>Période précédente : {{ d.previousDailyM3 === null ? '—' : (d.previousDailyM3 | number:'1.0-2') }} m³/j</li>
          <li>Variation : {{ d.variationPct === null ? '—' : (d.variationPct | number:'1.0-1') }} %</li>
          <li>Fuite déjà ouverte : {{ d.openLeak ? 'oui' : 'non' }}</li>
          <li>Recommandation : {{ d.recommendation }}</li>
        </ul>
      }

      @if (repair(); as r) {
        <h6>Bâtiment #{{ r.buildingId }} : {{ r.decision }}</h6>
        <p>{{ r.argument }}</p>
        <ul class="mb-2">
          <li>Fuites sur 12 mois : {{ r.leaksLast12Months }} (intervalles : {{ r.intervalTrend }})</li>
          <li>Eau perdue : {{ r.waterLostM3 | number:'1.0-2' }} m³, soit {{ r.waterCostTnd | number:'1.0-2' }} TND</li>
          <li>Coût à ce jour : {{ r.costSoFarTnd | number:'1.0-2' }} TND</li>
          <li>Projection sur 12 mois : {{ r.projectedNext12MonthsTnd | number:'1.0-2' }} TND</li>
          <li>Coût du remplacement : {{ r.replacementCostTnd === null ? 'inconnu' : (r.replacementCostTnd | number:'1.0-2') + ' TND' }}</li>
          <li>Rentabilisé en : {{ r.paybackMonths === null ? '—' : (r.paybackMonths | number:'1.0-1') + ' mois' }}</li>
        </ul>
      }

      @if (sources(); as s) {
        <div class="d-flex flex-wrap gap-2 small">
          @for (e of s | keyvalue; track e.key) {
            <c-badge [color]="e.value === 'OK' ? 'success' : 'secondary'">{{ e.key }} : {{ e.value }}</c-badge>
          }
        </div>
      }
    </c-card-body>
  </c-card>
  `
})
export class AnalysesComponent {
  private service = inject(LeakService);

  buttons: { kind: Analysis; label: string }[] = [
    { kind: 'priorities', label: 'Priorités (tous)' },
    { kind: 'diagnostic', label: 'Diagnostic' },
    { kind: 'drift', label: 'Dérive' },
    { kind: 'repair', label: 'Réparer ou remplacer' }
  ];

  buildingId = signal<number | null>(1);
  days = signal<number | null>(7);
  current = signal<Analysis | null>(null);
  loading = signal(false);
  error = signal('');

  priorities = signal<Priorities | null>(null);
  diagnostic = signal<Diagnostic | null>(null);
  drift = signal<Drift | null>(null);
  repair = signal<RepairOrReplace | null>(null);
  sources = signal<Sources | null>(null);

  run(kind: Analysis): void {
    this.priorities.set(null);
    this.diagnostic.set(null);
    this.drift.set(null);
    this.repair.set(null);
    this.sources.set(null);
    this.error.set('');
    this.current.set(kind);

    if (kind === 'priorities') {
      this.fetch(this.service.priorities(), r => this.priorities.set(r));
      return;
    }
    const id = this.buildingId();
    if (!id || id < 1) { this.error.set('Indiquez un numéro de bâtiment.'); return; }

    if (kind === 'diagnostic') {
      this.fetch(this.service.diagnostic(id), r => { this.diagnostic.set(r); this.sources.set(r.sources); });
    } else if (kind === 'drift') {
      const days = this.days();
      if (!days || days < 1) { this.error.set('Indiquez un nombre de jours.'); return; }
      this.fetch(this.service.drift(id, days), r => this.drift.set(r));
    } else {
      this.fetch(this.service.repairOrReplace(id), r => { this.repair.set(r); this.sources.set(r.sources); });
    }
  }

  private fetch<T>(call: Observable<T>, show: (result: T) => void): void {
    this.loading.set(true);
    call.subscribe({
      next: r => { show(r); this.loading.set(false); },
      error: (e: HttpErrorResponse) => { this.error.set(this.explain(e)); this.loading.set(false); }
    });
  }

  /**
   * Deux 503 différents : le service Fuites répond mais un service dont il dépend est éteint
   * (corps avec status, verdict ou sources), ou la Gateway a ouvert son circuit (corps avec message).
   */
  private explain(e: HttpErrorResponse): string {
    if (e.status !== 503) return describeError(e);
    const body = e.error;
    if (body?.sources) {
      this.sources.set(body.sources);
      return 'Diagnostic impossible : les services Consommation, Bâtiments et Interventions sont éteints (503).';
    }
    if (body?.status === 'BUILDING_INDISPONIBLE') {
      return 'Priorités indisponibles : le service Bâtiments est éteint (503).';
    }
    if (body?.verdict === 'WATER_INDISPONIBLE') {
      return 'Dérive indisponible : le service Consommation est éteint (503).';
    }
    return 'Analyse indisponible : la Gateway a coupé l\'accès, souvent parce que les services des autres sont éteints (503). Réessayez dans 10 secondes.';
  }

  priorityColor(p: string): string {
    return ({ CRITIQUE: 'danger', ELEVEE: 'warning', MOYENNE: 'info', FAIBLE: 'success' } as Record<string, string>)[p] ?? 'secondary';
  }
}
