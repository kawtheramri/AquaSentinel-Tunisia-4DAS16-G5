import { Component, inject, OnInit, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { DecimalPipe } from '@angular/common';
import {
  BadgeComponent,
  ButtonDirective,
  CardBodyComponent,
  CardComponent,
  CardHeaderComponent,
  TableDirective
} from '@coreui/angular';
import { BillingService, Invoice, Projection, Proposal, QuotaAlert } from './billing.service';
import { TariffPlansComponent } from './tariff-plans.component';

@Component({
  selector: 'app-facturation',
  standalone: true,
  imports: [
    DecimalPipe,
    CardComponent,
    CardHeaderComponent,
    CardBodyComponent,
    TableDirective,
    BadgeComponent,
    ButtonDirective,
    TariffPlansComponent
  ],
  template: `
  <c-card class="mb-4">
    <c-card-header><strong>Facturation d'un bâtiment</strong></c-card-header>
    <c-card-body>
      <div class="row g-3 align-items-end">
        <div class="col-md-3">
          <label class="form-label" for="building">Bâtiment (ID)</label>
          <input id="building" type="number" min="1" class="form-control" [value]="buildingId()"
                 (input)="changeBuilding(+$any($event.target).value)" />
        </div>
        <div class="col-md-3">
          <label class="form-label" for="month">Mois</label>
          <input id="month" type="month" class="form-control" [value]="month()"
                 (input)="month.set($any($event.target).value)" />
        </div>
        <div class="col-md-6 d-flex gap-2 flex-wrap">
          <button cButton color="primary" (click)="load()">Actualiser</button>
          <button cButton color="success" [disabled]="busy()" (click)="generate()">Générer la facture</button>
        </div>
      </div>
      @if (error()) { <div class="alert alert-danger mt-3 mb-0">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success mt-3 mb-0">{{ message() }}</div> }
    </c-card-body>
  </c-card>

  <div class="row">
    <div class="col-lg-5">
      <c-card class="mb-4">
        <c-card-header><strong>Projection de fin de mois</strong></c-card-header>
        <c-card-body>
          @if (projection(); as p) {
            <p>
              <c-badge [color]="riskColor(p.risk)">{{ p.risk }}</c-badge>
              relevés jusqu'au {{ p.lastReadingDate }}
            </p>
            <p class="mb-1">Consommé : <strong>{{ p.consumedM3 | number:'1.0-2' }} m³</strong></p>
            <p class="mb-1">Prévu : <strong>{{ p.projectedM3 | number:'1.0-2' }} m³</strong> pour un quota de {{ p.quotaM3 | number:'1.0-2' }} m³</p>
            <p class="mb-0">Montant estimé : <strong>{{ p.projectedAmount | number:'1.3-3' }} TND</strong></p>
          } @else {
            <span class="text-body-secondary">Aucune projection pour ce mois</span>
          }
        </c-card-body>
      </c-card>
    </div>
    <div class="col-lg-7">
      <c-card class="mb-4">
        <c-card-header><strong>Proposition tarifaire (31 jours)</strong></c-card-header>
        <c-card-body>
          @if (proposal(); as t) {
            <p>{{ t.category }}, {{ t.occupants }} occupants, quota recommandé :
              <strong>{{ t.recommendedQuotaM3 | number:'1.0-2' }} m³</strong></p>
            <table cTable small responsive>
              <thead><tr><th>Scénario</th><th>m³</th><th>Surtaxe</th><th>Total TND</th></tr></thead>
              <tbody>
                @for (s of t.scenarios; track s.label) {
                  <tr>
                    <td>{{ s.label }}</td>
                    <td>{{ s.consumptionM3 | number:'1.0-2' }}</td>
                    <td>{{ s.surcharge | number:'1.3-3' }}</td>
                    <td>{{ s.total | number:'1.3-3' }}</td>
                  </tr>
                }
              </tbody>
            </table>
          } @else {
            <span class="text-body-secondary">Aucune proposition</span>
          }
        </c-card-body>
      </c-card>
    </div>
  </div>

  @if (alerts().length) {
    @for (a of alerts(); track a.id) {
      <div class="alert" [class.alert-danger]="a.level === 'EXCEEDED'" [class.alert-warning]="a.level === 'WARNING'">
        {{ a.billingMonth }} : {{ a.level }}, {{ a.consumedM3 | number:'1.0-2' }} m³ consommés
        sur un quota de {{ a.quotaM3 | number:'1.0-2' }} m³
      </div>
    }
  }

  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <strong>Factures</strong>
      <div class="d-flex gap-2 align-items-center">
        <label class="small" for="repair">Intervention (ID)</label>
        <input id="repair" type="number" min="1" class="form-control form-control-sm" style="width: 90px"
               [value]="repairId() ?? ''" (input)="repairId.set(+$any($event.target).value || null)" />
      </div>
    </c-card-header>
    <c-card-body>
      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th>Numéro</th><th>Période</th><th>m³ / quota</th><th>Surtaxe</th>
            <th>Total TND</th><th>Statut</th><th>Actions</th>
          </tr>
        </thead>
        <tbody>
          @for (i of invoices(); track i.id) {
            <tr>
              <td>{{ i.invoiceNumber }}</td>
              <td>{{ i.periodStart }} → {{ i.periodEnd }}</td>
              <td>{{ i.consumptionM3 | number:'1.0-2' }} / {{ i.quotaM3 | number:'1.0-2' }}</td>
              <td>{{ i.surchargeAmount | number:'1.3-3' }}</td>
              <td class="fw-semibold">{{ i.totalAmount | number:'1.3-3' }}</td>
              <td><c-badge [color]="statusColor(i.status)">{{ i.status }}</c-badge></td>
              <td>
                @if (i.status === 'DRAFT' || i.status === 'PROVISIONAL') {
                  <button cButton size="sm" color="info" class="me-1" [disabled]="busy()" (click)="adjust(i)">Dégrever</button>
                  <button cButton size="sm" color="primary" class="me-1" [disabled]="busy()" (click)="finalize(i)">Finaliser</button>
                }
                @if (i.status === 'FINAL') {
                  <button cButton size="sm" color="success" class="me-1" [disabled]="busy()" (click)="pay(i)">Marquer payée</button>
                }
                @if (i.status !== 'PAID') {
                  <button cButton size="sm" color="danger" [disabled]="busy()" (click)="remove(i)">
                    {{ confirmId() === i.id ? 'Confirmer ?' : 'Supprimer' }}
                  </button>
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="7" class="text-center text-body-secondary py-4">Aucune facture</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <app-tariff-plans (changed)="load()" />
  `
})
export class FacturationComponent implements OnInit {
  private service = inject(BillingService);

  buildingId = signal(1);
  month = signal(new Date().toISOString().substring(0, 7));
  repairId = signal<number | null>(null);
  busy = signal(false);
  confirmId = signal<number | null>(null);
  error = signal('');
  message = signal('');

  invoices = signal<Invoice[]>([]);
  projection = signal<Projection | null>(null);
  proposal = signal<Proposal | null>(null);
  alerts = signal<QuotaAlert[]>([]);

  ngOnInit(): void {
    this.load();
  }

  changeBuilding(id: number): void {
    this.buildingId.set(id);
    this.invoices.set([]);
    this.projection.set(null);
    this.proposal.set(null);
    this.alerts.set([]);
  }

  load(): void {
    const id = this.buildingId();
    this.error.set('');
    this.projection.set(null);
    this.proposal.set(null);
    this.service.invoices(id).subscribe({
      next: data => this.invoices.set(data),
      error: e => this.fail(e)
    });
    // 404 = pas encore de données : la carte reste vide
    this.service.projection(id, this.month()).subscribe({
      next: p => this.projection.set(p),
      error: e => this.ignoreNotFound(e)
    });
    this.service.proposal(id).subscribe({
      next: t => this.proposal.set(t),
      error: e => this.ignoreNotFound(e)
    });
    this.service.alerts(id).subscribe({
      next: a => this.alerts.set(a),
      error: e => this.fail(e)
    });
  }

  generate(): void {
    const [year, month] = this.month().split('-').map(Number);
    const lastDay = new Date(year, month, 0).getDate();
    this.run(() => this.service.generate(this.buildingId(), `${this.month()}-01`, `${this.month()}-${lastDay}`)
      .subscribe({ next: i => this.done(`Facture ${i.invoiceNumber} générée`), error: e => this.fail(e) }));
  }

  adjust(invoice: Invoice): void {
    const repair = this.repairId();
    if (!repair) {
      this.error.set("Saisissez l'ID de l'intervention de réparation");
      return;
    }
    this.run(() => this.service.adjust(invoice.id, repair).subscribe({
      next: r => this.done(`Dégrèvement : ${r.removedM3} m³ retirés, ${r.savedAmount} TND économisés`),
      error: e => this.fail(e)
    }));
  }

  finalize(invoice: Invoice): void {
    this.run(() => this.service.setStatus(invoice.id, 'FINAL')
      .subscribe({ next: () => this.done('Facture finalisée'), error: e => this.fail(e) }));
  }

  pay(invoice: Invoice): void {
    this.run(() => this.service.setStatus(invoice.id, 'PAID')
      .subscribe({ next: () => this.done('Facture payée'), error: e => this.fail(e) }));
  }

  remove(invoice: Invoice): void {
    if (this.confirmId() !== invoice.id) {
      this.confirmId.set(invoice.id);
      return;
    }
    this.confirmId.set(null);
    this.run(() => this.service.remove(invoice.id)
      .subscribe({ next: () => this.done('Facture supprimée'), error: e => this.fail(e) }));
  }

  riskColor(risk: string): string {
    return risk === 'EXCEEDED' ? 'danger' : risk === 'WARNING' ? 'warning' : 'success';
  }

  statusColor(status: string): string {
    const map: Record<string, string> = {
      DRAFT: 'secondary', PROVISIONAL: 'warning', FINAL: 'primary', PAID: 'success', CANCELLED: 'danger'
    };
    return map[status] ?? 'secondary';
  }

  private run(action: () => void): void {
    this.busy.set(true);
    this.error.set('');
    this.message.set('');
    action();
  }

  private done(message: string): void {
    this.busy.set(false);
    this.message.set(message);
    this.load();
  }

  private ignoreNotFound(e: HttpErrorResponse): void {
    if (e.status !== 404) this.fail(e);
  }

  private fail(e: HttpErrorResponse): void {
    this.busy.set(false);
    this.error.set(e.error?.error ?? e.error?.message ?? `Erreur ${e.status} via la Gateway`);
  }
}
