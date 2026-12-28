import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, PieceService } from './piece.service';
import {
  PART_STATUSES, PartCategory, PartStatus, Reservation, SparePart, SparePartInput,
  StockMovement, Supplier
} from './piece.model';
import { ReservationsComponent } from './reservations.component';
import { ReferentielComponent } from './referentiel.component';
import { PilotageComponent } from './pilotage.component';

type RowPanel = 'adjust' | 'reservations' | 'movements' | 'delete';
type Tab = 'catalogue' | 'reservations' | 'referentiel' | 'pilotage';

@Component({
  selector: 'app-pieces',
  standalone: true,
  imports: [DatePipe, DecimalPipe, FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective, ReservationsComponent,
            ReferentielComponent, PilotageComponent],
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
  <div id="panel-catalogue" role="tabpanel" aria-labelledby="tab-catalogue" [hidden]="tab() !== 'catalogue'">
    <c-card class="mb-4" id="part-form">
      <c-card-header><strong>{{ editing() ? 'Modifier la pièce' : 'Nouvelle pièce' }}</strong></c-card-header>
      <c-card-body>
        <form class="row g-3 align-items-end" (ngSubmit)="save()">
          <div class="col-md-2"><label class="form-label" for="p-ref">Référence</label>
            <input id="p-ref" name="reference" class="form-control" [disabled]="!!editing()" [(ngModel)]="reference" /></div>
          <div class="col-md-3"><label class="form-label" for="p-name">Nom</label>
            <input id="p-name" name="name" class="form-control" [(ngModel)]="name" /></div>
          <div class="col-md-2"><label class="form-label" for="p-qty">Stock</label>
            <input id="p-qty" name="quantityInStock" type="number" min="0" class="form-control" [(ngModel)]="quantityInStock" /></div>
          <div class="col-md-2"><label class="form-label" for="p-min">Seuil min</label>
            <input id="p-min" name="minThreshold" type="number" min="0" class="form-control" [(ngModel)]="minThreshold" /></div>
          <div class="col-md-2"><label class="form-label" for="p-price">Prix unitaire</label>
            <input id="p-price" name="unitPrice" type="number" min="0" step="0.01" class="form-control" [(ngModel)]="unitPrice" /></div>
          <div class="col-md-3"><label class="form-label" for="p-desc">Description</label>
            <input id="p-desc" name="description" class="form-control" [(ngModel)]="description" /></div>
          <div class="col-md-2"><label class="form-label" for="p-unit">Unité</label>
            <input id="p-unit" name="unit" class="form-control" [(ngModel)]="unit" /></div>
          <div class="col-md-2"><label class="form-label" for="p-max">Capacité max</label>
            <input id="p-max" name="maxCapacity" type="number" min="1" class="form-control" [(ngModel)]="maxCapacity" /></div>
          <div class="col-md-2"><label class="form-label" for="p-loc">Emplacement</label>
            <input id="p-loc" name="storageLocation" class="form-control" [(ngModel)]="storageLocation" /></div>
          <div class="col-md-2"><label class="form-label" for="p-cat">Catégorie</label>
            <select id="p-cat" name="categoryId" class="form-select" [(ngModel)]="categoryId">
              <option [ngValue]="null">—</option>
              @for (c of categories(); track c.id) { <option [ngValue]="c.id">{{ c.name }}</option> }
            </select></div>
          <div class="col-md-2"><label class="form-label" for="p-sup">Fournisseur</label>
            <select id="p-sup" name="supplierId" class="form-select" [(ngModel)]="supplierId">
              <option [ngValue]="null">—</option>
              @for (s of suppliers(); track s.id) { <option [ngValue]="s.id">{{ s.name }}</option> }
            </select></div>
          <div class="col-auto d-flex gap-2">
            <button cButton type="submit" color="primary" [disabled]="saving()">{{ editing() ? 'Enregistrer' : 'Créer' }}</button>
            @if (editing()) {
              <button cButton type="button" color="secondary" variant="outline" (click)="resetForm()">Annuler</button>
            }
          </div>
        </form>
        @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
      </c-card-body>
    </c-card>

    <c-card class="mb-4">
      <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
        <div>
          <strong>Catalogue des pièces de rechange</strong>
          <div class="small text-body-secondary">GET /api/parts via la Gateway</div>
        </div>
        <div class="d-flex flex-wrap gap-2 align-items-center">
          <input class="form-control form-control-sm" style="width: 12rem" placeholder="Rechercher…"
                 [(ngModel)]="search" (keyup.enter)="load()" />
          <select class="form-select form-select-sm" style="width: 10rem" [(ngModel)]="statusFilter" (change)="load()">
            <option value="">Tous statuts</option>
            @for (s of statuses; track s) { <option [value]="s">{{ s }}</option> }
          </select>
          <select class="form-select form-select-sm" style="width: 10rem" [(ngModel)]="categoryFilter" (change)="load()">
            <option [ngValue]="null">Toutes catégories</option>
            @for (c of categories(); track c.id) { <option [ngValue]="c.id">{{ c.name }}</option> }
          </select>
          <select class="form-select form-select-sm" style="width: 10rem" [(ngModel)]="supplierFilter" (change)="load()">
            <option [ngValue]="null">Tous fournisseurs</option>
            @for (s of suppliers(); track s.id) { <option [ngValue]="s.id">{{ s.name }}</option> }
          </select>
          <button cButton size="sm" color="info" (click)="load()">↻</button>
        </div>
      </c-card-header>
      <c-card-body>
        @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
        @if (message()) { <div class="alert alert-info">{{ message() }}</div> }

        <table cTable hover align="middle" responsive>
          <thead>
            <tr>
              <th>Référence</th><th>Pièce</th><th>Catégorie</th><th>Fournisseur</th>
              <th class="text-end">Stock</th><th class="text-end">Réservé</th><th class="text-end">Dispo</th>
              <th class="text-end">Seuil</th><th class="text-end">Prix</th><th class="text-end">Valeur</th>
              <th>Statut</th><th>Emplacement</th>
            </tr>
          </thead>
          <tbody>
            @for (p of parts(); track p.id) {
              <tr>
                <td class="fw-semibold">{{ p.reference }}</td>
                <td>{{ p.name }}</td>
                <td class="small">{{ p.category?.name ?? '—' }}</td>
                <td class="small">{{ p.supplier?.name ?? '—' }}</td>
                <td class="text-end">{{ p.quantityInStock }}</td>
                <td class="text-end">{{ p.reservedQuantity }}</td>
                <td class="text-end fw-semibold">{{ p.availableQuantity }}</td>
                <td class="text-end">{{ p.minThreshold }}</td>
                <td class="text-end">{{ p.unitPrice | number:'1.2-2' }}</td>
                <td class="text-end">{{ p.stockValue | number:'1.2-2' }}</td>
                <td><c-badge [color]="statusColor(p.status)" textColor="white">{{ p.status }}</c-badge></td>
                <td class="small">{{ p.storageLocation ?? '—' }}</td>
              </tr>
              <tr>
                <td colspan="12" class="pt-0">
                  <div class="d-flex flex-wrap gap-1">
                    <button cButton size="sm" color="warning" variant="outline" (click)="open(p, 'adjust')">Ajuster le stock</button>
                    <button cButton size="sm" color="info" variant="outline" (click)="open(p, 'reservations')">Réservations</button>
                    <button cButton size="sm" color="secondary" variant="outline" (click)="open(p, 'movements')">Mouvements</button>
                    <button cButton size="sm" color="primary" variant="outline" (click)="edit(p)">Modifier</button>
                    <button cButton size="sm" color="danger" variant="outline" (click)="open(p, 'delete')">Supprimer</button>
                  </div>
                </td>
              </tr>
              @if (panelPartId() === p.id) {
                <tr>
                  <td colspan="12" class="bg-body-tertiary">
                    @switch (panel()) {
                      @case ('adjust') {
                        <form class="d-flex flex-wrap gap-2 align-items-center" (ngSubmit)="adjust(p)">
                          <strong>Ajuster {{ p.reference }}</strong>
                          <label for="a-delta" class="mb-0">Delta (+ entrée / − sortie) :</label>
                          <input id="a-delta" name="delta" type="number" class="form-control form-control-sm"
                                 style="width: 7rem" [(ngModel)]="adjustDelta" />
                          <label for="a-ref" class="mb-0">Référence :</label>
                          <input id="a-ref" name="reference" class="form-control form-control-sm"
                                 style="width: 12rem" [(ngModel)]="adjustReference" />
                          <button cButton type="submit" size="sm" color="primary" [disabled]="saving()">Valider</button>
                          <button cButton type="button" size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                        </form>
                      }
                      @case ('delete') {
                        <div class="d-flex flex-wrap gap-2 align-items-center">
                          <span>Supprimer définitivement {{ p.reference }} ?</span>
                          <button cButton size="sm" color="danger" [disabled]="saving()" (click)="remove(p)">Oui, supprimer</button>
                          <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Annuler</button>
                        </div>
                      }
                      @case ('reservations') {
                        <strong>Réservations de {{ p.reference }}</strong>
                        @if (partReservations(); as list) {
                          <ul class="my-2">
                            @for (r of list; track r.id) {
                              <li>#{{ r.id }} · {{ r.quantity }} · {{ r.status }}
                                @if (r.maintenanceRequestId) { · intervention #{{ r.maintenanceRequestId }} }
                                @if (r.expiresAt) { · expire le {{ r.expiresAt | date:'dd/MM/yyyy HH:mm' }} }
                              </li>
                            } @empty { <li>Aucune réservation</li> }
                          </ul>
                        } @else { <div class="text-body-secondary">Chargement…</div> }
                        <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                      }
                      @case ('movements') {
                        <strong>Mouvements de stock de {{ p.reference }}</strong>
                        @if (partMovements(); as list) {
                          <ul class="my-2">
                            @for (m of list; track m.id) {
                              <li>{{ m.movementDate | date:'dd/MM/yyyy HH:mm' }} · {{ m.type }} · {{ m.quantity }}
                                @if (m.reference) { <span class="text-body-secondary">({{ m.reference }})</span> }
                              </li>
                            } @empty { <li>Aucun mouvement</li> }
                          </ul>
                        } @else { <div class="text-body-secondary">Chargement…</div> }
                        <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                      }
                    }
                  </td>
                </tr>
              }
            } @empty {
              <tr><td colspan="12" class="text-center text-body-secondary py-3">Aucune pièce</td></tr>
            }
          </tbody>
        </table>
      </c-card-body>
    </c-card>
  </div>

  <div id="panel-reservations" role="tabpanel" aria-labelledby="tab-reservations" [hidden]="tab() !== 'reservations'">
    <app-pieces-reservations />
  </div>

  <div id="panel-referentiel" role="tabpanel" aria-labelledby="tab-referentiel" [hidden]="tab() !== 'referentiel'">
    <app-pieces-referentiel (changed)="loadReferentiel()" />
  </div>

  <div id="panel-pilotage" role="tabpanel" aria-labelledby="tab-pilotage" [hidden]="tab() !== 'pilotage'">
    <app-pieces-pilotage />
  </div>
  `,
  styles: []
})
export class PiecesComponent implements OnInit {
  private service = inject(PieceService);

  tabs: { label: string; value: Tab }[] = [
    { label: 'Catalogue', value: 'catalogue' },
    { label: 'Réservations', value: 'reservations' },
    { label: 'Catégories & fournisseurs', value: 'referentiel' },
    { label: 'Réappro & pilotage', value: 'pilotage' }
  ];
  tab = signal<Tab>('catalogue');
  statuses = PART_STATUSES;

  parts = signal<SparePart[]>([]);
  categories = signal<PartCategory[]>([]);
  suppliers = signal<Supplier[]>([]);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');
  formError = signal('');

  // Filtres
  search = '';
  statusFilter = signal<PartStatus | ''>('');
  categoryFilter = signal<number | null>(null);
  supplierFilter = signal<number | null>(null);

  // Formulaire pièce
  editing = signal<SparePart | null>(null);
  reference = '';
  name = '';
  description = '';
  unit = '';
  quantityInStock = signal<number | null>(0);
  minThreshold = signal<number | null>(0);
  maxCapacity = signal<number | null>(null);
  unitPrice = signal<number | null>(0);
  storageLocation = '';
  categoryId = signal<number | null>(null);
  supplierId = signal<number | null>(null);

  // Panneau d'action sous une ligne
  panel = signal<RowPanel | null>(null);
  panelPartId = signal<number | null>(null);
  adjustDelta = signal<number | null>(1);
  adjustReference = '';
  partReservations = signal<Reservation[] | null>(null);
  partMovements = signal<StockMovement[] | null>(null);

  statusColor(status: PartStatus): string {
    return status === 'AVAILABLE' ? 'success' : status === 'LOW_STOCK' ? 'warning' : 'danger';
  }

  ngOnInit(): void {
    this.loadReferentiel();
    this.load();
  }

  loadReferentiel(): void {
    this.service.getCategories().subscribe({ next: c => this.categories.set(c), error: e => this.error.set(describeError(e)) });
    this.service.getSuppliers().subscribe({ next: s => this.suppliers.set(s), error: e => this.error.set(describeError(e)) });
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getParts({
      status: this.statusFilter(), categoryId: this.categoryFilter(),
      supplierId: this.supplierFilter(), search: this.search
    }).subscribe({
      next: data => { this.parts.set(data); this.loading.set(false); },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  // ----- Créer et modifier -----
  edit(p: SparePart): void {
    this.editing.set(p);
    this.reference = p.reference;
    this.name = p.name;
    this.description = p.description ?? '';
    this.unit = p.unit ?? '';
    this.quantityInStock.set(p.quantityInStock);
    this.minThreshold.set(p.minThreshold);
    this.maxCapacity.set(p.maxCapacity);
    this.unitPrice.set(p.unitPrice);
    this.storageLocation = p.storageLocation ?? '';
    this.categoryId.set(p.category?.id ?? null);
    this.supplierId.set(p.supplier?.id ?? null);
    this.formError.set('');
    document.getElementById('part-form')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }

  resetForm(): void {
    this.editing.set(null);
    this.reference = '';
    this.name = '';
    this.description = '';
    this.unit = '';
    this.quantityInStock.set(0);
    this.minThreshold.set(0);
    this.maxCapacity.set(null);
    this.unitPrice.set(0);
    this.storageLocation = '';
    this.categoryId.set(null);
    this.supplierId.set(null);
    this.formError.set('');
  }

  save(): void {
    this.formError.set('');
    this.message.set('');
    const editing = this.editing();
    const qty = this.quantityInStock();
    const min = this.minThreshold();
    const price = this.unitPrice();
    if (!this.reference.trim() || !this.name.trim()) {
      this.formError.set('Indiquez une référence et un nom de pièce.'); return;
    }
    if (qty === null || min === null || price === null || qty < 0 || min < 0 || price < 0) {
      this.formError.set('Indiquez un stock, un seuil et un prix positifs.'); return;
    }
    const input: SparePartInput = {
      reference: this.reference.trim(), name: this.name.trim(),
      description: this.description.trim() || null, unit: this.unit.trim() || null,
      quantityInStock: qty, minThreshold: min,
      maxCapacity: this.maxCapacity(), unitPrice: price,
      storageLocation: this.storageLocation.trim() || null,
      categoryId: this.categoryId(), supplierId: this.supplierId()
    };
    this.saving.set(true);
    (editing ? this.service.updatePart(editing.id, input) : this.service.createPart(input)).subscribe({
      next: p => {
        this.saving.set(false);
        this.resetForm();
        this.message.set(`Pièce ${editing ? 'modifiée' : 'créée'} : ${p.reference} (${p.status}).`);
        this.load();
      },
      error: e => { this.saving.set(false); this.formError.set(describeError(e)); }
    });
  }

  // ----- Actions sur une ligne -----
  open(p: SparePart, panel: RowPanel): void {
    this.panel.set(panel);
    this.panelPartId.set(p.id);
    this.adjustDelta.set(1);
    this.adjustReference = `Ajustement manuel ${p.reference}`;
    this.error.set('');
    this.message.set('');
    if (panel !== 'reservations' && panel !== 'movements') return;
    if (panel === 'reservations') {
      this.partReservations.set(null);
      this.service.partReservations(p.id).subscribe({
        next: list => { if (this.panelPartId() === p.id) this.partReservations.set(list); },
        error: e => { this.closePanel(); this.error.set(describeError(e)); }
      });
    } else {
      this.partMovements.set(null);
      this.service.partMovements(p.id).subscribe({
        next: list => { if (this.panelPartId() === p.id) this.partMovements.set(list); },
        error: e => { this.closePanel(); this.error.set(describeError(e)); }
      });
    }
  }

  closePanel(): void {
    this.panel.set(null);
    this.panelPartId.set(null);
  }

  adjust(p: SparePart): void {
    const delta = this.adjustDelta();
    if (delta === null || delta === 0) {
      this.formError.set('Indiquez un delta non nul.'); return;
    }
    this.saving.set(true);
    this.service.adjustStock(p.id, { delta, reference: this.adjustReference.trim() || null }).subscribe({
      next: updated => this.actionDone(`Stock ajusté pour ${updated.reference} : ${updated.quantityInStock}.`),
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  remove(p: SparePart): void {
    this.saving.set(true);
    this.service.deletePart(p.id).subscribe({
      next: () => {
        if (this.editing()?.id === p.id) this.resetForm();
        this.actionDone(`Pièce ${p.reference} supprimée.`);
      },
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  private actionDone(msg: string): void {
    this.saving.set(false);
    this.closePanel();
    this.message.set(msg);
    this.load();
  }
}
