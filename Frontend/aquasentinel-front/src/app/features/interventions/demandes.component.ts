import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { MaintenanceRequestService, describeError } from './maintenance-request.service';
import {
  MaintenanceRequest, MaintenancePriority, MaintenanceStatus,
  CreateMaintenanceRequest
} from './maintenance-request.model';

type StatusFilter = MaintenanceStatus | 'ALL';
type PriorityFilter = MaintenancePriority | 'ALL';

@Component({
  selector: 'app-interventions-demandes',
  standalone: true,
  imports: [
    DatePipe, DecimalPipe, FormsModule,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, BadgeComponent, ButtonDirective
  ],
  template: `
  <!-- Encadré de création / modification -->
  <c-card class="mb-4" id="demande-form">
    <c-card-header><strong>{{ editing() ? 'Modifier la demande' : 'Nouvelle demande' }}</strong></c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end" (ngSubmit)="save()">
        <div class="col-md-2">
          <label class="form-label" for="d-building">Bâtiment</label>
          <input id="d-building" name="buildingId" type="number" min="1" class="form-control"
                 [(ngModel)]="buildingId" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="d-priority">Priorité</label>
          <select id="d-priority" name="priority" class="form-select" [(ngModel)]="formPriority">
            @for (p of priorityOptions; track p) { <option [value]="p">{{ p }}</option> }
          </select>
        </div>
        <div class="col-md-2">
          <label class="form-label" for="d-date">Date prévue</label>
          <input id="d-date" name="scheduledDate" type="date" class="form-control" [(ngModel)]="scheduledDate" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="d-loss">Perte estimée (m³/j)</label>
          <input id="d-loss" name="estimatedLossM3Day" type="number" min="0" step="any" class="form-control"
                 [(ngModel)]="estimatedLossM3Day" />
        </div>
        <div class="col-md-2">
          <label class="form-label" for="d-leak">Identifiant de fuite</label>
          <input id="d-leak" name="leakDetectionId" class="form-control" [(ngModel)]="leakDetectionId" />
        </div>
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">
            {{ editing() ? 'Enregistrer' : 'Créer' }}
          </button>
          @if (editing()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="resetForm()">Annuler</button>
          }
        </div>
      </form>
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ formError() }}</div> }
      @if (infoMessage()) { <div class="alert alert-success mt-3 mb-0" role="alert">{{ infoMessage() }}</div> }
    </c-card-body>
  </c-card>

  <!-- Filtres + tableau -->
  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Demandes</strong>
        <div class="small text-body-secondary">GET /api/maintenance-requests via la Gateway</div>
      </div>
      <div class="d-flex flex-wrap gap-2">
        @for (f of statusFilters; track f.value) {
          <button cButton size="sm"
                  [color]="statusFilter() === f.value ? 'primary' : 'secondary'"
                  variant="outline"
                  [active]="statusFilter() === f.value"
                  (click)="statusFilter.set(f.value)">
            {{ f.label }} @if (f.value !== 'ALL') { ({{ countByStatus(f.value) }}) }
          </button>
        }
        @for (p of priorityFilters; track p) {
          <button cButton size="sm"
                  [color]="priorityFilter() === p ? 'primary' : 'secondary'"
                  variant="outline"
                  [active]="priorityFilter() === p"
                  (click)="priorityFilter.set(p)">
            {{ p }}
          </button>
        }
        <div class="d-flex align-items-center gap-1">
          <input type="text" class="form-control form-control-sm" placeholder="ID ou bâtiment"
                 [(ngModel)]="search" style="width: 12rem" />
        </div>
        <button cButton size="sm" color="info" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (infoMessage()) { <div class="alert alert-info">{{ infoMessage() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th (click)="sortBy('id')">ID
              @if (sortField() === 'id') { <span class="small">{{ sortDir() === 1 ? '▲' : '▼' }}</span> }
            </th>
            <th (click)="sortBy('buildingId')">Bâtiment
              @if (sortField() === 'buildingId') { <span class="small">{{ sortDir() === 1 ? '▲' : '▼' }}</span> }
            </th>
            <th (click)="sortBy('priority')">Priorité
              @if (sortField() === 'priority') { <span class="small">{{ sortDir() === 1 ? '▲' : '▼' }}</span> }
            </th>
            <th (click)="sortBy('status')">Statut
              @if (sortField() === 'status') { <span class="small">{{ sortDir() === 1 ? '▲' : '▼' }}</span> }
            </th>
            <th (click)="sortBy('scheduledDate')">Date prévue</th>
            <th class="text-end" (click)="sortBy('estimatedLossM3Day')">Perte (m³/j)</th>
            <th class="text-end">Coût</th>
            <th class="text-center">À réaffecter</th>
            <th class="text-center">Escaladée</th>
          </tr>
        </thead>
        <tbody>
          @for (m of paged(); track m.id) {
            <tr class="demande-row" (click)="viewDetails(m)">
              <td>{{ m.id }}</td>
              <td>{{ m.buildingId }}</td>
              <td><c-badge [color]="priorityColor(m.priority)">{{ m.priority }}</c-badge></td>
              <td><c-badge [color]="statusColor(m.status)" textColor="white">{{ m.status }}</c-badge></td>
              <td>{{ m.scheduledDate | date:'dd/MM/yyyy' }}</td>
              <td class="text-end fw-semibold">{{ m.estimatedLossM3Day | number:'1.0-2' }}</td>
              <td class="text-end fw-semibold">{{ ((m.laborCost ?? 0) + (m.partsCost ?? 0)) | number:'1.2-2' }}</td>
              <td class="text-center"><c-badge [color]="m.toReassign ? 'warning' : 'secondary'"
                                               [textColor]="m.toReassign ? 'white' : ''">{{ m.toReassign ? 'Oui' : '—' }}</c-badge></td>
              <td class="text-center"><c-badge [color]="m.escalated ? 'danger' : 'secondary'"
                                               [textColor]="m.escalated ? 'white' : ''">{{ m.escalated ? 'Oui' : '—' }}</c-badge></td>
            </tr>
            @if (panelOpenId() === m.id) {
              <tr>
                <td colspan="9" class="bg-body-tertiary p-0">
                  <c-card class="mb-0">
                    <c-card-header class="d-flex justify-content-between align-items-center">
                      <div>
                        <strong>Détail de la demande #{{ m.id }}</strong>
                      </div>
                      <button cButton size="sm" color="secondary" variant="outline" (click)="closePanel()">Fermer</button>
                    </c-card-header>
                    <c-card-body>
                      <div class="row g-3 mb-3">
                        <div class="col-md-4">
                          <strong>Bâtiment</strong> : {{ m.buildingId }}
                        </div>
                        <div class="col-md-4">
                          <strong>Priorité</strong> : <c-badge [color]="priorityColor(m.priority)">{{ m.priority }}</c-badge>
                        </div>
                        <div class="col-md-4">
                          <strong>Statut</strong> : <c-badge [color]="statusColor(m.status)" textColor="white">{{ m.status }}</c-badge>
                        </div>
                        <div class="col-md-4">
                          <strong>Date prévue</strong> : {{ m.scheduledDate | date:'dd/MM/yyyy' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Clôturée le</strong> : {{ m.completedAt | date:'dd/MM/yyyy HH:mm' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Perte estimée</strong> : {{ m.estimatedLossM3Day | number:'1.0-2' }} m³/j
                        </div>
                        <div class="col-md-4">
                          <strong>Coût main-d'œuvre</strong> : {{ (m.laborCost ?? 0) | number:'1.2-2' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Coût pièces</strong> : {{ (m.partsCost ?? 0) | number:'1.2-2' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Coût total</strong> : {{ ((m.laborCost ?? 0) + (m.partsCost ?? 0)) | number:'1.2-2' }}
                        </div>
                        <div class="col-md-4">
                          <strong>À réaffecter</strong> : {{ m.toReassign ? 'Oui' : 'Non' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Escaladée</strong> : {{ m.escalated ? 'Oui' : 'Non' }}
                        </div>
                        <div class="col-md-4">
                          <strong>Identifiant de fuite</strong> : {{ m.leakDetectionId ?? '—' }}
                        </div>
                      </div>

                      <strong>Techniciens affectés</strong>
                      @if (m.assignments && m.assignments.length) {
                        <ul class="mt-2 mb-3">
                          @for (a of m.assignments; track a.id) {
                            <li>
                              Technicien {{ a.technicianId }} {{ a.technicianName ? '(' + a.technicianName + ')' : '' }}
                              @if (a.assignedAt) { — affecté le {{ a.assignedAt | date:'dd/MM/yyyy HH:mm' }} }
                              @if (a.unassignedAt) { — retiré le {{ a.unassignedAt | date:'dd/MM/yyyy HH:mm' }} }
                              @if (a.reason) { — {{ a.reason }} }
                            </li>
                          }
                        </ul>
                      } @else {
                        <p class="text-body-secondary mt-2 mb-3">Aucune affectation</p>
                      }

                      <strong>Pièces utilisées</strong>
                      @if (m.parts && m.parts.length) {
                        <table cTable hover align="middle" responsive class="mt-2 mb-3">
                          <thead>
                            <tr>
                              <th>Référence</th><th class="text-end">Quantité</th><th class="text-end">Prix unitaire</th>
                              <th class="text-end">Sous-total</th><th>Statut réservation</th>
                            </tr>
                          </thead>
                          <tbody>
                            @for (p of m.parts; track p.id) {
                              <tr>
                                <td>{{ p.partReference }}</td>
                                <td class="text-end">{{ p.quantity }}</td>
                                <td class="text-end">{{ p.unitPrice | number:'1.2-2' }}</td>
                                <td class="text-end">{{ (p.unitPrice ?? 0) * p.quantity | number:'1.2-2' }}</td>
                                <td>{{ p.reservationStatus ?? '—' }}</td>
                              </tr>
                            }
                          </tbody>
                        </table>
                      } @else {
                        <p class="text-body-secondary mt-2 mb-3">Aucune pièce</p>
                      }

                      <strong>Rapport d'intervention</strong>
                      @if (m.report) {
                        <div class="mt-2 mb-3">
                          <p><strong>Résumé</strong> : {{ m.report.summary }}</p>
                          <p><strong>Travail effectué</strong> : {{ m.report.workDone }}</p>
                          <p><strong>Durée</strong> : {{ m.report.durationHours }} h</p>
                          <p><strong>Rédigé le</strong> : {{ m.report.writtenAt | date:'dd/MM/yyyy HH:mm' }}</p>
                        </div>
                      } @else {
                        <p class="text-body-secondary mt-2 mb-3">Aucun rapport</p>
                      }

                      <strong>Historique des statuts</strong>
                      @if (m.history && m.history.length) {
                        <ul class="mt-2 mb-3">
                          @for (h of m.history; track h.id) {
                            <li>
                              {{ h.oldStatus ?? '—' }} → {{ h.newStatus }}
                              le {{ h.changedAt | date:'dd/MM/yyyy HH:mm' }}
                              @if (h.description) { — {{ h.description }} }
                            </li>
                          }
                        </ul>
                      } @else {
                        <p class="text-body-secondary mt-2 mb-3">Aucun historique</p>
                      }

                      <div class="d-flex gap-2 mt-3">
                        <button cButton color="primary" variant="outline" (click)="editFromPanel(m)">Modifier</button>
                        @if (deletingId() === m.id) {
                          <div class="d-flex align-items-center">
                            <span class="small text-danger">Confirmer la suppression ?</span>
                            <button cButton size="sm" color="danger" (click)="confirmDelete()">Oui, supprimer</button>
                            <button cButton size="sm" color="secondary" variant="outline" (click)="cancelDelete()">Annuler</button>
                          </div>
                        } @else {
                          <button cButton color="danger" variant="outline" (click)="requestDelete(m)">Supprimer</button>
                        }
                      </div>
                    </c-card-body>
                  </c-card>
                </td>
              </tr>
            }
          } @empty {
            <tr>
              <td colspan="9" class="text-center text-body-secondary py-4">
                {{ loading() ? 'Chargement…' : 'Aucune demande' }}
              </td>
            </tr>
          }
        </tbody>
      </table>

      <div class="d-flex justify-content-between align-items-center mt-2">
        <small class="text-body-secondary">Page {{ currentPage() }} sur {{ totalPages() }}</small>
        <div class="d-flex gap-1">
          <button cButton size="sm" color="secondary" variant="outline"
                  [disabled]="currentPage() === 1" (click)="prevPage()">‹</button>
          <button cButton size="sm" color="secondary" variant="outline"
                  [disabled]="currentPage() === totalPages()" (click)="nextPage()">›</button>
        </div>
      </div>
    </c-card-body>
  </c-card>
  `,
  styles: [`.demande-row { cursor: pointer; } .demande-row > td { border-bottom: 0; }`]
})
export class DemandesComponent implements OnInit {
  private service = inject(MaintenanceRequestService);

  demandes = signal<MaintenanceRequest[]>([]);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  infoMessage = signal('');
  formError = signal('');

  statusFilter = signal<StatusFilter>('ALL');
  priorityFilter = signal<PriorityFilter>('ALL');
  search = signal('');

  sortField = signal<'id' | 'buildingId' | 'priority' | 'status' | 'scheduledDate' | 'estimatedLossM3Day'>('id');
  sortDir = signal<1 | -1>(-1);

  pageSize = 10;
  currentPage = signal(1);

  editing = signal<MaintenanceRequest | null>(null);
  panelOpenId = signal<number | null>(null);
  deletingId = signal<number | null>(null);
  buildingId = signal<number | null>(null);
  formPriority = signal<MaintenancePriority>('MEDIUM');
  scheduledDate = signal<string>(new Date().toISOString().substring(0, 10));
  estimatedLossM3Day = signal<number | null>(null);
  leakDetectionId = signal<string>('');

  statusFilters: { label: string; value: StatusFilter }[] = [
    { label: 'Toutes', value: 'ALL' },
    { label: 'Ouvertes', value: 'OPEN' },
    { label: 'Affectées', value: 'ASSIGNED' },
    { label: 'En cours', value: 'IN_PROGRESS' },
    { label: 'En attente de pièces', value: 'WAITING_PART' },
    { label: 'Terminées', value: 'COMPLETED' },
    { label: 'Annulées', value: 'CANCELLED' }
  ];

  priorityFilters: PriorityFilter[] = ['ALL', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
  priorityOptions: MaintenancePriority[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getAll().subscribe({
      next: data => { this.demandes.set(data); this.loading.set(false); },
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  countByStatus(status: MaintenanceStatus): number {
    return this.demandes().filter(d => d.status === status).length;
  }

  filteredAndSorted = computed(() => {
    const sf = this.statusFilter();
    const pf = this.priorityFilter();
    const q = this.search().toLowerCase();
    let list = this.demandes().filter(d =>
      (sf === 'ALL' || d.status === sf) &&
      (pf === 'ALL' || d.priority === pf) &&
      (q === '' || String(d.id).includes(q) || String(d.buildingId).includes(q))
    );
    const dir = this.sortDir();
    const field = this.sortField();
    list.sort((a, b) => {
      const av = a[field as keyof MaintenanceRequest];
      const bv = b[field as keyof MaintenanceRequest];
      if (av === null || av === undefined) return 1;
      if (bv === null || bv === undefined) return -1;
      if (av < bv) return -1 * dir;
      if (av > bv) return 1 * dir;
      return 0;
    });
    return list;
  });

  totalPages = computed(() => Math.max(1, Math.ceil(this.filteredAndSorted().length / this.pageSize)));

  paged = computed(() => {
    const start = (this.currentPage() - 1) * this.pageSize;
    return this.filteredAndSorted().slice(start, start + this.pageSize);
  });

  sortBy(field: 'id' | 'buildingId' | 'priority' | 'status' | 'scheduledDate' | 'estimatedLossM3Day'): void {
    if (this.sortField() === field) {
      this.sortDir.set(this.sortDir() === 1 ? -1 : 1);
    } else {
      this.sortField.set(field);
      this.sortDir.set(1);
    }
    this.currentPage.set(1);
  }

  prevPage(): void { if (this.currentPage() > 1) this.currentPage.set(this.currentPage() - 1); }

  nextPage(): void { if (this.currentPage() < this.totalPages()) this.currentPage.set(this.currentPage() + 1); }

  private readonly priorityColorMap: Record<string, string> = {
    CRITICAL: 'danger', HIGH: 'warning', MEDIUM: 'info', LOW: 'success'
  };
  private readonly statusColorMap: Record<string, string> = {
    COMPLETED: 'success', IN_PROGRESS: 'warning', ASSIGNED: 'primary',
    OPEN: 'secondary', WAITING_PART: 'info', CANCELLED: 'danger'
  };

  priorityColor(p?: MaintenancePriority): string {
    return this.priorityColorMap[p ?? ''] ?? 'secondary';
  }

  statusColor(s?: MaintenanceStatus): string {
    return this.statusColorMap[s ?? ''] ?? 'secondary';
  }

  edit(m: MaintenanceRequest): void {
    this.editing.set(m);
    this.buildingId.set(m.buildingId);
    this.formPriority.set(m.priority);
    this.scheduledDate.set(m.scheduledDate ?? '');
    this.estimatedLossM3Day.set(m.estimatedLossM3Day ?? null);
    this.leakDetectionId.set(m.leakDetectionId ?? '');
    this.formError.set('');
  }

  resetForm(): void {
    this.editing.set(null);
    this.buildingId.set(null);
    this.formPriority.set('MEDIUM');
    this.scheduledDate.set(new Date().toISOString().substring(0, 10));
    this.estimatedLossM3Day.set(null);
    this.leakDetectionId.set('');
    this.formError.set('');
  }

  save(): void {
    this.formError.set('');
    const bid = this.buildingId();
    if (!bid || bid < 1) { this.formError.set('Le bâtiment est obligatoire (entier ≥ 1).'); return; }
    if (!this.scheduledDate()) { this.formError.set('La date prévue est obligatoire.'); return; }

    const payload: CreateMaintenanceRequest = {
      buildingId: bid,
      priority: this.formPriority(),
      scheduledDate: this.scheduledDate() || undefined,
      leakDetectionId: this.leakDetectionId() || undefined,
      estimatedLossM3Day: this.estimatedLossM3Day()
    };

    this.saving.set(true);
    const obs = this.editing()
      ? this.service.update(this.editing()!.id, payload)
      : this.service.create(payload);
    obs.subscribe({
      next: () => {
        this.saving.set(false);
        this.resetForm();
        this.infoMessage.set(`Demande ${this.editing() ? 'modifiée' : 'créée'} avec succès.`);
        this.load();
      },
      error: err => {
        this.saving.set(false);
        this.formError.set(describeError(err));
      }
    });
  }

  viewDetails(m: MaintenanceRequest): void {
    this.panelOpenId.set(this.panelOpenId() === m.id ? null : m.id);
    this.deletingId.set(null);
    this.error.set('');
    this.infoMessage.set('');
  }

  closePanel(): void {
    this.panelOpenId.set(null);
    this.deletingId.set(null);
  }

  editFromPanel(m: MaintenanceRequest): void {
    this.closePanel();
    this.edit(m);
  }

  requestDelete(m: MaintenanceRequest): void {
    this.deletingId.set(m.id);
    this.error.set('');
  }

  cancelDelete(): void {
    this.deletingId.set(null);
    this.error.set('');
  }

  confirmDelete(): void {
    const id = this.deletingId();
    if (!id) return;
    this.error.set('');
    this.saving.set(true);
    this.service.delete(id).subscribe({
      next: () => {
        this.saving.set(false);
        this.deletingId.set(null);
        this.panelOpenId.set(null);
        this.infoMessage.set(`Demande #${id} supprimée.`);
        this.load();
      },
      error: err => {
        this.saving.set(false);
        this.error.set(describeError(err));
      }
    });
  }
}