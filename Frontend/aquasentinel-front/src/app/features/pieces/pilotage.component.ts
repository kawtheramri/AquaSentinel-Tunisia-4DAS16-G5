import { Component, inject, signal } from '@angular/core';
import { DecimalPipe, KeyValuePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, PieceService } from './piece.service';
import {
  MonthlyConsumptionStat, ReadinessCheckRequest, ReadinessCheckResponse, RepairKitRequest,
  RepairKitResponse, RestockPlanRequest, RestockPlanResponse, RestockSuggestion,
  SmartReserveResponse, StockValuation
} from './piece.model';

type StockAnalysis = 'valuation' | 'suggestions' | 'stats' | 'plan';

@Component({
  selector: 'app-pieces-pilotage',
  standalone: true,
  imports: [DecimalPipe, KeyValuePipe, FormsModule, CardComponent, CardHeaderComponent,
            CardBodyComponent, TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header>
      <strong>Valorisation, réapprovisionnement et statistiques</strong>
      <div class="small text-body-secondary">GET /api/parts/valuation · /restock-suggestions · /stats/monthly</div>
    </c-card-header>
    <c-card-body>
      <div class="d-flex flex-wrap gap-2 mb-3">
        @for (b of buttons; track b.kind) {
          <button cButton size="sm" [color]="analysis() === b.kind ? 'primary' : 'secondary'"
                  variant="outline" [active]="analysis() === b.kind" (click)="run(b.kind)">{{ b.label }}</button>
        }
      </div>

      @if (loading()) { <div class="text-body-secondary">Chargement…</div> }
      @if (error()) { <div class="alert alert-warning mb-3" role="alert">{{ error() }}</div> }

      @if (valuation(); as v) {
        <div class="row g-3 mb-3">
          <div class="col-md-3"><div class="border rounded p-3">
            <div class="small text-body-secondary">Valeur totale du stock</div>
            <div class="fs-5 fw-semibold">{{ v.totalStockValue | number:'1.2-2' }} TND</div>
          </div></div>
          <div class="col-md-3"><div class="border rounded p-3">
            <div class="small text-body-secondary">Références</div>
            <div class="fs-5 fw-semibold">{{ v.totalPartsCount }}</div>
          </div></div>
          <div class="col-md-3"><div class="border rounded p-3">
            <div class="small text-body-secondary">Unités en stock / réservées</div>
            <div class="fs-5 fw-semibold">{{ v.totalUnitsInStock }} / {{ v.totalReservedUnits }}</div>
          </div></div>
        </div>
        <h6>Valeur par catégorie</h6>
        <table cTable hover align="middle" responsive>
          <thead><tr><th>Catégorie</th><th class="text-end">Valeur (TND)</th></tr></thead>
          <tbody>
            @for (entry of v.valueByCategory | keyvalue; track entry.key) {
              <tr><td>{{ entry.key }}</td><td class="text-end">{{ entry.value | number:'1.2-2' }}</td></tr>
            } @empty { <tr><td colspan="2" class="text-center text-body-secondary py-3">Aucune donnée</td></tr> }
          </tbody>
        </table>
      }

      @if (suggestions(); as list) {
        <table cTable hover align="middle" responsive>
          <thead><tr>
            <th>Référence</th><th>Pièce</th><th>Statut</th><th class="text-end">Dispo</th>
            <th class="text-end">Seuil</th><th class="text-end">Max</th><th class="text-end">À commander</th>
            <th>Fournisseur</th><th class="text-end">Délai (j)</th><th class="text-end">Coût estimé</th>
          </tr></thead>
          <tbody>
            @for (s of list; track s.partId) {
              <tr>
                <td class="fw-semibold">{{ s.reference }}</td><td>{{ s.name }}</td>
                <td><c-badge [color]="s.status === 'AVAILABLE' ? 'success' : s.status === 'LOW_STOCK' ? 'warning' : 'danger'" textColor="white">{{ s.status }}</c-badge></td>
                <td class="text-end">{{ s.availableQuantity }}</td><td class="text-end">{{ s.minThreshold }}</td>
                <td class="text-end">{{ s.maxCapacity ?? '—' }}</td>
                <td class="text-end fw-semibold">{{ s.suggestedOrderQuantity }}</td>
                <td class="small">{{ s.supplierName ?? '—' }}</td>
                <td class="text-end">{{ s.leadTimeDays ?? '—' }}</td>
                <td class="text-end">{{ s.estimatedOrderCost | number:'1.2-2' }}</td>
              </tr>
            } @empty { <tr><td colspan="10" class="text-center text-body-secondary py-3">Aucun réapprovisionnement suggéré</td></tr> }
          </tbody>
        </table>
      }

      @if (monthlyStats(); as list) {
        <table cTable hover align="middle" responsive>
          <thead><tr><th>Mois</th><th>Référence</th><th class="text-end">Quantité consommée</th></tr></thead>
          <tbody>
            @for (m of list; track m.month + m.partReference) {
              <tr><td>{{ m.month }}</td><td>{{ m.partReference }}</td><td class="text-end">{{ m.totalConsumedQuantity }}</td></tr>
            } @empty { <tr><td colspan="3" class="text-center text-body-secondary py-3">Aucune consommation enregistrée</td></tr> }
          </tbody>
        </table>
      }

      @if (restockPlan(); as p) {
        <p>
          Horizon {{ p.horizonDays }} j · interventions actives : {{ p.activeInterventions }} ·
          fuites critiques : {{ p.activeCriticalLeaks }} · coût estimé :
          <strong>{{ p.totalEstimatedCost | number:'1.2-2' }} TND</strong>
        </p>
        <table cTable hover align="middle" responsive>
          <thead><tr>
            <th>Référence</th><th>Pièce</th><th>Priorité</th><th class="text-end">Dispo</th>
            <th class="text-end">Demande projetée</th><th class="text-end">Déficit</th>
            <th class="text-end">À commander</th><th>À commander avant</th><th class="text-end">Coût</th>
          </tr></thead>
          <tbody>
            @for (i of p.items; track i.partId) {
              <tr>
                <td class="fw-semibold">{{ i.reference }}</td><td>{{ i.name }}</td>
                <td><c-badge [color]="i.priority === 'CRITICAL' || i.priority === 'HIGH' ? 'danger' : i.priority === 'MEDIUM' ? 'warning' : 'secondary'" textColor="white">{{ i.priority }}</c-badge></td>
                <td class="text-end">{{ i.availableQuantity }}</td><td class="text-end">{{ i.projectedDemand }}</td>
                <td class="text-end">{{ i.projectedDeficit }}</td>
                <td class="text-end fw-semibold">{{ i.suggestedOrderQty }}</td>
                <td class="small">{{ i.orderByDate ?? '—' }}</td><td class="text-end">{{ i.estimatedCost | number:'1.2-2' }}</td>
              </tr>
            } @empty { <tr><td colspan="9" class="text-center text-body-secondary py-3">Aucun besoin de réapprovisionnement</td></tr> }
          </tbody>
        </table>
      }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Orchestration inter-services</strong>
      <div class="small text-body-secondary">POST /api/parts/orchestration/… via la Gateway</div>
    </c-card-header>
    <c-card-body>
      @if (orchError()) { <div class="alert alert-warning mb-3" role="alert">{{ orchError() }}</div> }
      @if (orchMessage()) { <div class="alert alert-info mb-3" role="alert">{{ orchMessage() }}</div> }

      <div class="row g-4">
        <div class="col-lg-6">
          <h6>Réservation intelligente</h6>
          <form class="row g-2 align-items-end" (ngSubmit)="smartReserve()">
            <div class="col-4"><label class="form-label" for="sr-maint">Intervention ID</label>
              <input id="sr-maint" name="maintenanceRequestId" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="smartMaintId" /></div>
            <div class="col-4"><label class="form-label" for="sr-ref">Référence</label>
              <input id="sr-ref" name="partReference" class="form-control form-control-sm" [(ngModel)]="smartReference" /></div>
            <div class="col-2"><label class="form-label" for="sr-qty">Qté</label>
              <input id="sr-qty" name="quantity" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="smartQuantity" /></div>
            <div class="col-2"><button cButton type="submit" size="sm" color="primary">Lancer</button></div>
          </form>
          @if (smartResult(); as r) {
            <div class="small mt-2">
              <c-badge [color]="r.decision === 'RESERVED' ? 'success' : 'warning'">{{ r.decision }}</c-badge>
              {{ r.reason }}
            </div>
          }
        </div>

        <div class="col-lg-6">
          <h6>Kit de réparation (fuite)</h6>
          <form class="row g-2 align-items-end" (ngSubmit)="recommendKit()">
            <div class="col-6"><label class="form-label" for="rk-leak">ID fuite</label>
              <input id="rk-leak" name="leakDetectionId" class="form-control form-control-sm" [(ngModel)]="kitLeakId" /></div>
            <div class="col-3"><label class="form-label" for="rk-maint">Intervention ID</label>
              <input id="rk-maint" name="maintenanceRequestId" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="kitMaintenanceId" /></div>
            <div class="col-3"><button cButton type="submit" size="sm" color="primary">Recommander</button></div>
            <div class="col-12 form-check">
              <input id="rk-reserve" name="reserve" type="checkbox" class="form-check-input" [(ngModel)]="kitReserve" />
              <label class="form-check-label" for="rk-reserve">Réserver les pièces disponibles</label>
            </div>
          </form>
          @if (kitResult(); as k) {
            <div class="small mt-2">
              Risque {{ k.riskLevel ?? '—' }} · couverture {{ (k.fulfillmentRate * 100) | number:'1.0-0' }} % ·
              coût estimé {{ k.estimatedKitCost | number:'1.2-2' }} TND
            </div>
          }
        </div>

        <div class="col-lg-6">
          <h6>Readiness check intervention</h6>
          <form class="row g-2 align-items-end" (ngSubmit)="readiness()">
            <div class="col-4"><label class="form-label" for="rc-maint">Intervention ID</label>
              <input id="rc-maint" name="maintenanceRequestId" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="readinessMaintId" /></div>
            <div class="col-5"><label class="form-label" for="rc-ref">Référence</label>
              <input id="rc-ref" name="partReference" class="form-control form-control-sm" [(ngModel)]="readinessReference" /></div>
            <div class="col-3"><label class="form-label" for="rc-qty">Qté</label>
              <input id="rc-qty" name="quantity" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="readinessQuantity" /></div>
            <div class="col-12"><button cButton type="submit" size="sm" color="primary">Vérifier la préparation</button></div>
          </form>
          @if (readinessResult(); as r) {
            <div class="small mt-2">
              <c-badge [color]="r.ready ? 'success' : 'danger'">{{ r.ready ? 'PRÊTE' : 'BLOQUÉE' }}</c-badge>
              Score {{ r.readinessScore }} %
              @if (r.blockingReasons.length) { · {{ r.blockingReasons.join(' ; ') }} }
            </div>
          }
        </div>

        <div class="col-lg-6">
          <h6>Plan de réapprovisionnement prédictif</h6>
          <form class="row g-2 align-items-end" (ngSubmit)="generatePlan()">
            <div class="col-6"><label class="form-label" for="rp-days">Horizon (jours)</label>
              <input id="rp-days" name="horizonDays" type="number" min="1" class="form-control form-control-sm" [(ngModel)]="planHorizon" /></div>
            <div class="col-6"><button cButton type="submit" size="sm" color="primary">Générer le plan</button></div>
          </form>
        </div>
      </div>
    </c-card-body>
  </c-card>
  `,
  styles: []
})
export class PilotageComponent {
  private service = inject(PieceService);

  buttons: { label: string; kind: StockAnalysis }[] = [
    { label: 'Valorisation', kind: 'valuation' },
    { label: 'Suggestions de réappro', kind: 'suggestions' },
    { label: 'Consommation mensuelle', kind: 'stats' },
    { label: 'Plan prédictif', kind: 'plan' }
  ];
  analysis = signal<StockAnalysis | null>(null);
  loading = signal(false);
  error = signal('');
  valuation = signal<StockValuation | null>(null);
  suggestions = signal<RestockSuggestion[] | null>(null);
  monthlyStats = signal<MonthlyConsumptionStat[] | null>(null);
  restockPlan = signal<RestockPlanResponse | null>(null);

  orchError = signal('');
  orchMessage = signal('');
  smartMaintId = 1;
  smartReference = 'JNT-20MM';
  smartQuantity = 1;
  smartResult = signal<SmartReserveResponse | null>(null);
  kitLeakId = '';
  kitMaintenanceId = 1;
  kitReserve = false;
  kitResult = signal<RepairKitResponse | null>(null);
  readinessMaintId = 1;
  readinessReference = 'JNT-20MM';
  readinessQuantity = 1;
  readinessResult = signal<ReadinessCheckResponse | null>(null);
  planHorizon = 14;

  run(kind: StockAnalysis): void {
    this.analysis.set(kind);
    this.loading.set(true);
    this.error.set('');
    this.valuation.set(null);
    this.suggestions.set(null);
    this.monthlyStats.set(null);
    this.restockPlan.set(null);
    const obs: Observable<unknown> =
      kind === 'valuation' ? this.service.valuation()
      : kind === 'suggestions' ? this.service.restockSuggestions()
      : kind === 'stats' ? this.service.monthlyStats()
      : this.service.generateRestockPlan({ horizonDays: this.planHorizon });
    obs.subscribe({
      next: data => {
        this.loading.set(false);
        if (kind === 'valuation') this.valuation.set(data as StockValuation);
        else if (kind === 'suggestions') this.suggestions.set(data as RestockSuggestion[]);
        else if (kind === 'stats') this.monthlyStats.set(data as MonthlyConsumptionStat[]);
        else this.restockPlan.set(data as RestockPlanResponse);
      },
      error: e => { this.loading.set(false); this.error.set(describeError(e)); }
    });
  }

  smartReserve(): void {
    this.orchError.set('');
    this.orchMessage.set('');
    this.service.smartReserve({
      maintenanceRequestId: this.smartMaintId,
      partReference: this.smartReference,
      quantity: this.smartQuantity
    }).subscribe({
      next: r => this.smartResult.set(r),
      error: e => this.orchError.set(describeError(e))
    });
  }

  recommendKit(): void {
    this.orchError.set('');
    this.orchMessage.set('');
    const req: RepairKitRequest = {
      leakDetectionId: this.kitLeakId, reserve: this.kitReserve,
      maintenanceRequestId: this.kitMaintenanceId || null
    };
    this.service.recommendRepairKit(req).subscribe({
      next: k => this.kitResult.set(k),
      error: e => this.orchError.set(describeError(e))
    });
  }

  readiness(): void {
    this.orchError.set('');
    this.orchMessage.set('');
    const req: ReadinessCheckRequest = {
      items: [{ partReference: this.readinessReference, quantity: this.readinessQuantity }],
      reserveIfAvailable: false
    };
    this.service.readinessCheck(this.readinessMaintId, req).subscribe({
      next: r => this.readinessResult.set(r),
      error: e => this.orchError.set(describeError(e))
    });
  }

  generatePlan(): void {
    this.error.set('');
    this.analysis.set('plan');
    const req: RestockPlanRequest = { horizonDays: this.planHorizon };
    this.service.generateRestockPlan(req).subscribe({
      next: p => { this.valuation.set(null); this.suggestions.set(null); this.monthlyStats.set(null); this.restockPlan.set(p); },
      error: e => this.error.set(describeError(e))
    });
  }
}
