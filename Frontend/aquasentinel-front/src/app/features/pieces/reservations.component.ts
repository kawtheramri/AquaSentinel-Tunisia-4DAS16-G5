import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, PieceService } from './piece.service';
import { RESERVATION_STATUSES, Reservation, ReservationStatus, SparePart, StockMovement } from './piece.model';

@Component({
  selector: 'app-pieces-reservations',
  standalone: true,
  imports: [DatePipe, FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header><strong>Nouvelle réservation</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="create()">
        <div class="col-md-3"><label class="form-label" for="r-part">Pièce</label>
          <select id="r-part" name="partReference" class="form-select" [(ngModel)]="partReference">
            @for (p of parts(); track p.id) { <option [value]="p.reference">{{ p.reference }} — {{ p.name }} ({{ p.availableQuantity }} dispo)</option> }
          </select></div>
        <div class="col-md-2"><label class="form-label" for="r-qty">Quantité</label>
          <input id="r-qty" name="quantity" type="number" min="1" class="form-control" [(ngModel)]="quantity" /></div>
        <div class="col-md-2"><label class="form-label" for="r-maint">Demande d'intervention</label>
          <input id="r-maint" name="maintenanceRequestId" type="number" min="1" class="form-control" [(ngModel)]="maintenanceRequestId" /></div>
        <div class="col-auto">
          <button cButton type="submit" color="primary" [disabled]="saving()">Réserver</button>
        </div>
      </form>
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Réservations de pièces</strong>
        <div class="small text-body-secondary">GET /api/reservations via la Gateway</div>
      </div>
      <div class="d-flex flex-wrap gap-2 align-items-center">
        <select class="form-select form-select-sm" style="width: 10rem" [(ngModel)]="statusFilter" (change)="load()">
          <option value="">Tous statuts</option>
          @for (s of statuses; track s) { <option [value]="s">{{ s }}</option> }
        </select>
        <input class="form-control form-control-sm" style="width: 11rem" type="number" min="1"
               placeholder="Intervention ID" [(ngModel)]="maintenanceFilter" (keyup.enter)="load()" />
        <button cButton size="sm" color="info" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-info">{{ message() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th>ID</th><th>Pièce</th><th class="text-end">Qté</th><th>Statut</th>
            <th>Intervention</th><th>Réservée le</th><th>Expire le</th><th>Origine</th>
          </tr>
        </thead>
        <tbody>
          @for (r of reservations(); track r.id) {
            <tr>
              <td>#{{ r.id }}</td>
              <td>{{ r.sparePart?.reference }} — {{ r.sparePart?.name }}</td>
              <td class="text-end fw-semibold">{{ r.quantity }}</td>
              <td><c-badge [color]="statusColor(r.status)" textColor="white">{{ r.status }}</c-badge></td>
              <td>{{ r.maintenanceRequestId ? '#' + r.maintenanceRequestId : '—' }}</td>
              <td class="small">{{ r.reservedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td class="small">{{ r.expiresAt ? (r.expiresAt | date:'dd/MM/yyyy HH:mm') : '—' }}</td>
              <td class="small">{{ r.source ?? '—' }}</td>
            </tr>
            <tr>
              <td colspan="8" class="pt-0">
                <div class="d-flex flex-wrap gap-1">
                  @if (r.status === 'HOLD' || r.status === 'RESERVED') {
                    <button cButton size="sm" color="warning" variant="outline"
                            [disabled]="saving()" (click)="release(r)">Libérer</button>
                    <button cButton size="sm" color="success" variant="outline"
                            [disabled]="saving()" (click)="confirmUsage(r)">Confirmer l'usage</button>
                  }
                  <button cButton size="sm" color="secondary" variant="outline" (click)="showMovements(r)">Mouvements</button>
                </div>
              </td>
            </tr>
            @if (panelReservationId() === r.id) {
              <tr>
                <td colspan="8" class="bg-body-tertiary">
                  <strong>Mouvements de la réservation #{{ r.id }}</strong>
                  @if (movements(); as list) {
                    <ul class="my-2">
                      @for (m of list; track m.id) {
                        <li>{{ m.movementDate | date:'dd/MM/yyyy HH:mm' }} · {{ m.type }} · {{ m.quantity }}
                          @if (m.reference) { <span class="text-body-secondary">({{ m.reference }})</span> }
                        </li>
                      } @empty { <li>Aucun mouvement</li> }
                    </ul>
                  } @else { <div class="text-body-secondary">Chargement…</div> }
                  <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                </td>
              </tr>
            }
          } @empty {
            <tr><td colspan="8" class="text-center text-body-secondary py-3">Aucune réservation</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `,
  styles: []
})
export class ReservationsComponent implements OnInit {
  private service = inject(PieceService);

  statuses = RESERVATION_STATUSES;
  parts = signal<SparePart[]>([]);
  reservations = signal<Reservation[]>([]);
  saving = signal(false);
  error = signal('');
  message = signal('');
  formError = signal('');

  statusFilter = signal<ReservationStatus | ''>('');
  maintenanceFilter = signal<number | null>(null);

  partReference = '';
  quantity = 1;
  maintenanceRequestId = signal<number | null>(null);

  panelReservationId = signal<number | null>(null);
  movements = signal<StockMovement[] | null>(null);

  statusColor(status: ReservationStatus): string {
    switch (status) {
      case 'HOLD': return 'info';
      case 'RESERVED': return 'primary';
      case 'CONSUMED': return 'success';
      case 'RELEASED': return 'secondary';
      case 'EXPIRED': return 'dark';
    }
  }

  ngOnInit(): void {
    this.service.getParts().subscribe({
      next: list => { this.parts.set(list); if (!this.partReference && list.length) this.partReference = list[0].reference; },
      error: e => this.error.set(describeError(e))
    });
    this.load();
  }

  load(): void {
    this.error.set('');
    this.service.getReservations({
      status: this.statusFilter(), maintenanceRequestId: this.maintenanceFilter()
    }).subscribe({
      next: data => this.reservations.set(data),
      error: e => this.error.set(describeError(e))
    });
  }

  create(): void {
    this.formError.set('');
    this.message.set('');
    const maintId = this.maintenanceRequestId();
    if (!this.partReference || !maintId || this.quantity < 1) {
      this.formError.set('Indiquez une pièce, une quantité ≥ 1 et un ID d’intervention.'); return;
    }
    this.saving.set(true);
    this.service.reserve({ partReference: this.partReference, quantity: this.quantity, maintenanceRequestId: maintId })
      .subscribe({
        next: r => { this.saving.set(false); this.message.set(`Réservation #${r.id} créée (${r.status}).`); this.load(); },
        error: e => { this.saving.set(false); this.formError.set(describeError(e)); }
      });
  }

  release(r: Reservation): void {
    this.saving.set(true);
    this.service.releaseReservation(r.id).subscribe({
      next: () => this.done(`Réservation #${r.id} libérée.`),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  confirmUsage(r: Reservation): void {
    this.saving.set(true);
    this.service.confirmUsageReservation(r.id).subscribe({
      next: () => this.done(`Consommation confirmée pour la réservation #${r.id}.`),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  showMovements(r: Reservation): void {
    this.panelReservationId.set(r.id);
    this.movements.set(null);
    this.service.reservationMovements(r.id).subscribe({
      next: list => { if (this.panelReservationId() === r.id) this.movements.set(list); },
      error: e => { this.closePanel(); this.error.set(describeError(e)); }
    });
  }

  closePanel(): void {
    this.panelReservationId.set(null);
  }

  private done(msg: string): void {
    this.saving.set(false);
    this.message.set(msg);
    this.load();
  }
}
