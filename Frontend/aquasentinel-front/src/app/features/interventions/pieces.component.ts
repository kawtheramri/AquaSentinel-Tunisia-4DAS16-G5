import { DecimalPipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { MaintenanceRequestService, describeError } from './maintenance-request.service';
import { MaintenanceRequest, PartUsage } from './maintenance-request.model';

type ReservationStatus = 'PENDING' | 'RESERVED' | 'CONSUMED' | 'RELEASED';

@Component({
  selector: 'app-interventions-pieces',
  standalone: true,
  imports: [
    DecimalPipe, FormsModule,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, BadgeComponent, ButtonDirective
  ],
  template: `
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Pièces utilisées</strong>
        <div class="small text-body-secondary">Ajustement manuel du stock utilisé — POST/PUT/DELETE sur les pièces d’une demande</div>
      </div>
      <button cButton size="sm" color="info" (click)="loadRequests()">↻</button>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (infoMessage()) { <div class="alert alert-info">{{ infoMessage() }}</div> }

      <div class="row g-3 align-items-end mb-4">
        <div class="col-md-4">
          <label class="form-label" for="p-request">Demande</label>
          <select id="p-request" name="requestId" class="form-select" [(ngModel)]="selectedRequestId" (change)="onRequestChange()">
            <option value="">— Choisir une demande —</option>
            @for (r of requests(); track r.id) {
              <option [value]="r.id">#{{ r.id }} — Bâtiment {{ r.buildingId }} — {{ r.status }}</option>
            }
          </select>
        </div>
      </div>

      @if (!selectedRequestId()) {
        <div class="text-body-secondary">Sélectionnez une demande pour gérer ses pièces utilisées.</div>
      } @else {
        <c-card class="mb-4" id="part-form">
          <c-card-header><strong>{{ editingPart() ? 'Modifier la pièce' : 'Ajouter une pièce' }}</strong></c-card-header>
          <c-card-body>
            <form class="row g-3 align-items-end" (ngSubmit)="savePart()">
              <div class="col-md-3">
                <label class="form-label" for="p-ref">Référence pièce</label>
                <input id="p-ref" name="partReference" class="form-control" [(ngModel)]="partReference" />
              </div>
              <div class="col-md-2">
                <label class="form-label" for="p-qty">Quantité</label>
                <input id="p-qty" name="quantity" type="number" min="1" class="form-control" [(ngModel)]="quantity" />
              </div>
              <div class="col-md-2">
                <label class="form-label" for="p-price">Prix unitaire</label>
                <input id="p-price" name="unitPrice" type="number" min="0" step="any" class="form-control" [(ngModel)]="unitPrice" />
              </div>
              <div class="col-md-2">
                <label class="form-label" for="p-status">Statut réservation</label>
                <select id="p-status" name="reservationStatus" class="form-select" [(ngModel)]="reservationStatus">
                  @for (s of reservationStatuses; track s) { <option [value]="s">{{ s }}</option> }
                </select>
              </div>
              <div class="col-auto d-flex gap-2">
                <button cButton type="submit" color="primary" [disabled]="savingPart()">
                  {{ editingPart() ? 'Enregistrer' : 'Ajouter' }}
                </button>
                @if (editingPart()) {
                  <button cButton type="button" color="secondary" variant="outline" (click)="resetPartForm()">Annuler</button>
                }
              </div>
            </form>
            @if (partFormError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ partFormError() }}</div> }
          </c-card-body>
        </c-card>

        <c-card class="mb-4">
          <c-card-header>
            <strong>Pièces de la demande #{{ selectedRequestId() }}</strong>
          </c-card-header>
          <c-card-body>
            <table cTable hover align="middle" responsive>
              <thead>
                <tr>
                  <th>Référence</th><th class="text-end">Quantité</th><th class="text-end">Prix unitaire</th>
                  <th class="text-end">Sous-total</th><th>Statut réservation</th><th class="text-center">Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (p of parts(); track p.id) {
                  <tr>
                    <td>{{ p.partReference }}</td>
                    <td class="text-end">{{ p.quantity }}</td>
                    <td class="text-end">{{ p.unitPrice | number:'1.2-2' }}</td>
                    <td class="text-end fw-semibold">{{ ((p.unitPrice ?? 0) * p.quantity) | number:'1.2-2' }}</td>
                    <td><c-badge [color]="reservationBadgeColor(p.reservationStatus)">{{ p.reservationStatus ?? '—' }}</c-badge></td>
                    <td class="text-center">
                      <div class="d-flex gap-1 justify-content-center">
                        <button cButton size="sm" color="primary" variant="outline" (click)="editPart(p)">Modifier</button>
                        <button cButton size="sm" color="danger" variant="outline" (click)="requestDeletePart(p)">Supprimer</button>
                      </div>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="6" class="text-center text-body-secondary py-4">Aucune pièce utilisée</td></tr>
                }
              </tbody>
            </table>
            <div class="mt-2 text-end fw-semibold">
              Total pièces : {{ totalPartsCost() | number:'1.2-2' }}
            </div>
            @if (deletingPartId()) {
              <div class="alert alert-warning mt-3 mb-0 d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
                <span>Supprimer définitivement cette pièce utilisée ?</span>
                <span class="d-flex gap-2">
                  <button cButton size="sm" color="danger" (click)="confirmDeletePart()" [disabled]="savingPart()">Oui, supprimer</button>
                  <button cButton size="sm" color="secondary" variant="outline" (click)="cancelDeletePart()" [disabled]="savingPart()">Annuler</button>
                </span>
              </div>
            }
          </c-card-body>
        </c-card>
      }
    </c-card-body>
  </c-card>
  `,
  styles: []
})
export class PiecesComponent implements OnInit {
  private service = inject(MaintenanceRequestService);

  requests = signal<MaintenanceRequest[]>([]);
  parts = signal<PartUsage[]>([]);
  selectedRequestId = signal<number | null>(null);
  loading = signal(false);
  savingPart = signal(false);
  error = signal('');
  infoMessage = signal('');
  partFormError = signal('');

  editingPart = signal<PartUsage | null>(null);
  partReference = signal<string>('');
  quantity = signal<number | null>(null);
  unitPrice = signal<number | null>(null);
  reservationStatus = signal<ReservationStatus | null>(null);

  deletingPartId = signal<number | null>(null);
  deletingPartRequestId = signal<number | null>(null);

  reservationStatuses: ReservationStatus[] = ['PENDING', 'RESERVED', 'CONSUMED', 'RELEASED'];

  ngOnInit(): void { this.loadRequests(); }

  loadRequests(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getAll().subscribe({
      next: data => { this.requests.set(data); this.loading.set(false); },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  onRequestChange(): void {
    this.editingPart.set(null);
    this.resetPartForm();
    const id = this.selectedRequestId();
    if (!id) { this.parts.set([]); return; }
    this.loading.set(true);
    this.service.getParts(id).subscribe({
      next: data => { this.parts.set(data); this.loading.set(false); },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  totalPartsCost = (): number => {
    return this.parts().reduce((sum, p) => sum + ((p.unitPrice ?? 0) * p.quantity), 0);
  };

  reservationBadgeColor(s: ReservationStatus | null | undefined): string {
    return { PENDING: 'warning', RESERVED: 'info', CONSUMED: 'success', RELEASED: 'secondary' }[s ?? 'PENDING'] ?? 'secondary';
  }

  resetPartForm(): void {
    this.editingPart.set(null);
    this.partReference.set('');
    this.quantity.set(null);
    this.unitPrice.set(null);
    this.reservationStatus.set(null);
    this.partFormError.set('');
  }

  savePart(): void {
    this.partFormError.set('');
    const requestId = this.selectedRequestId();
    if (!requestId) { this.partFormError.set('Sélectionnez une demande.'); return; }
    const ref = this.partReference().trim();
    if (!ref) { this.partFormError.set('La référence de pièce est obligatoire.'); return; }
    const qty = this.quantity();
    if (!qty || qty < 1) { this.partFormError.set('La quantité doit être ≥ 1.'); return; }
    const price = this.unitPrice();
    if (price === null || price < 0) { this.partFormError.set('Le prix unitaire doit être ≥ 0.'); return; }

    const payload = {
      partReference: ref,
      quantity: qty,
      unitPrice: price,
      reservationStatus: this.reservationStatus() || undefined
    };

    this.savingPart.set(true);
    const obs = this.editingPart()
      ? this.service.updatePart(requestId, this.editingPart()!.id, payload)
      : this.service.createPart(requestId, payload);
    obs.subscribe({
      next: () => {
        this.savingPart.set(false);
        this.resetPartForm();
        this.infoMessage.set('Pièce enregistrée.');
        this.onRequestChange();
      },
      error: err => {
        this.savingPart.set(false);
        this.partFormError.set(describeError(err));
      }
    });
  }

  editPart(p: PartUsage): void {
    this.editingPart.set(p);
    this.partReference.set(p.partReference);
    this.quantity.set(p.quantity);
    this.unitPrice.set(p.unitPrice ?? null);
    this.reservationStatus.set(p.reservationStatus ?? null);
    this.partFormError.set('');
  }

  requestDeletePart(p: PartUsage): void {
    this.deletingPartId.set(p.id);
    this.deletingPartRequestId.set(this.selectedRequestId()!);
  }

  cancelDeletePart(): void {
    this.deletingPartId.set(null);
    this.deletingPartRequestId.set(null);
  }

  confirmDeletePart(): void {
    const id = this.deletingPartId();
    const requestId = this.deletingPartRequestId();
    if (!id || !requestId) return;
    this.error.set('');
    this.savingPart.set(true);
    this.service.deletePart(requestId, id).subscribe({
      next: () => {
        this.savingPart.set(false);
        this.deletingPartId.set(null);
        this.deletingPartRequestId.set(null);
        this.infoMessage.set('Pièce supprimée.');
        this.onRequestChange();
      },
      error: err => {
        this.savingPart.set(false);
        this.error.set(describeError(err));
      }
    });
  }
}