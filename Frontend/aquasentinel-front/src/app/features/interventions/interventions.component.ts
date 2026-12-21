import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import {
  BadgeComponent,
  ButtonDirective,
  CardBodyComponent,
  CardComponent,
  CardHeaderComponent,
  TableDirective
} from '@coreui/angular';
import { MaintenanceRequestService } from './maintenance-request.service';
import { MaintenanceRequest, MaintenancePriority, MaintenanceStatus } from './maintenance-request.model';

type PriorityFilter = MaintenancePriority | 'ALL';
type StatusFilter = MaintenanceStatus | 'ALL';

@Component({
  selector: 'app-interventions',
  standalone: true,
  imports: [
    DatePipe,
    DecimalPipe,
    CardComponent,
    CardHeaderComponent,
    CardBodyComponent,
    TableDirective,
    BadgeComponent,
    ButtonDirective
  ],
  template: `
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Nouvelle intervention</strong>
      </div>
    </c-card-header>
    <c-card-body>
      <div class="row g-3 align-items-end">
        <div class="col-md-3">
          <label class="form-label" for="buildingId">Bâtiment (ID)</label>
          <input id="buildingId" type="number" min="1" class="form-control"
                 [class.is-invalid]="formError() && !isBuildingValid()"
                 [value]="buildingId() ?? ''"
                 (input)="onBuildingInput($any($event.target).value)" />
        </div>
        <div class="col-md-3">
          <label class="form-label" for="formPriority">Priorité</label>
          <select id="formPriority" class="form-select"
                  [value]="formPriority()"
                  (change)="formPriority.set($any($event.target).value)">
            @for (p of priorityOptions; track p) {
              <option [value]="p" [selected]="p === formPriority()">{{ p }}</option>
            }
          </select>
        </div>
        <div class="col-md-3">
          <label class="form-label" for="scheduledDate">Date prévue</label>
          <input id="scheduledDate" type="date" class="form-control"
                 [class.is-invalid]="formError() && !scheduledDate()"
                 [value]="scheduledDate()"
                 (input)="scheduledDate.set($any($event.target).value)" />
        </div>
        <div class="col-md-3">
          <button cButton color="primary" [disabled]="saving()" (click)="create()">
            {{ saving() ? 'Envoi…' : 'Créer' }}
          </button>
        </div>
      </div>
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0">{{ formError() }}</div> }
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Interventions</strong>
        <div class="small text-body-secondary">GET /api/maintenance-requests via la Gateway</div>
      </div>
      <div class="d-flex gap-2 align-items-center">
        <select class="form-select form-select-sm" (change)="priority.set($any($event.target).value)">
          @for (p of priorities; track p) {
            <option [value]="p" [selected]="p === priority()">{{ p === 'ALL' ? 'Toutes priorités' : p }}</option>
          }
        </select>
        <select class="form-select form-select-sm" (change)="status.set($any($event.target).value)">
          @for (s of statuses; track s) {
            <option [value]="s" [selected]="s === status()">{{ s === 'ALL' ? 'Tous statuts' : s }}</option>
          }
        </select>
        <button cButton size="sm" color="success" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

      <table cTable hover align="middle" responsive>
        <thead>
          <tr>
            <th>ID</th>
            <th>Bâtiment</th>
            <th>Priorité</th>
            <th>Statut</th>
            <th>Date prévue</th>
            <th class="text-end">Perte estimée (m³/j)</th>
            <th class="text-end">Coût</th>
          </tr>
        </thead>
        <tbody>
          @for (m of filtered(); track m.id) {
            <tr role="button" (click)="viewDetails(m)">
              <td>{{ m.id }}</td>
              <td>{{ m.buildingId }}</td>
              <td><c-badge [color]="priorityColor(m.priority)">{{ m.priority }}</c-badge></td>
              <td><c-badge [color]="statusColor(m.status)" textColor="white">{{ m.status }}</c-badge></td>
              <td>{{ m.scheduledDate | date:'dd/MM/yyyy' }}</td>
              <td class="text-end fw-semibold">{{ m.estimatedLossM3Day | number:'1.0-2' }}</td>
              <td class="text-end fw-semibold">{{ (m.laborCost ?? 0) + (m.partsCost ?? 0) | number:'1.2-2' }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="7" class="text-center text-body-secondary py-4">
                {{ loading() ? 'Chargement…' : 'Aucune intervention' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  @if (selected(); as s) {
    <c-card class="mt-3">
      <c-card-header>
        <strong>Détails de l'intervention {{ s.id }}</strong>
      </c-card-header>
      <c-card-body>
        <p><strong>Bâtiment</strong> : {{ s.buildingId }}</p>
        <p><strong>Priorité</strong> : <c-badge [color]="priorityColor(s.priority)">{{ s.priority }}</c-badge></p>
        <p><strong>Statut</strong> : <c-badge [color]="statusColor(s.status)" textColor="white">{{ s.status }}</c-badge></p>
        <p><strong>Date prévue</strong> : {{ s.scheduledDate | date:'dd/MM/yyyy' }}</p>
        <p><strong>Perte estimée</strong> : {{ s.estimatedLossM3Day | number:'1.0-2' }} m³/j</p>
        <p><strong>Coût</strong> : {{ (s.laborCost ?? 0) + (s.partsCost ?? 0) | number:'1.2-2' }}</p>

        <strong>Techniciens affectés</strong>
        @if (s.assignments && s.assignments.length) {
          <ul class="mt-2">
            @for (a of s.assignments; track a.id) {
              <li>
                Technicien {{ a.technicianId }}
                @if (a.assignedAt) { — affecté le {{ a.assignedAt | date:'dd/MM/yyyy' }} }
                @if (a.unassignedAt) { — retiré le {{ a.unassignedAt | date:'dd/MM/yyyy' }} }
                @if (a.reason) { — {{ a.reason }} }
              </li>
            }
          </ul>
        } @else {
          <p class="text-body-secondary mt-2">Aucune affectation</p>
        }

        <strong>Historique</strong>
        @if (s.history && s.history.length) {
          <ul class="mt-2 mb-0">
            @for (h of s.history; track h.id) {
              <li>
                {{ h.oldStatus ?? '—' }} → {{ h.newStatus }}
                le {{ h.changedAt | date:'dd/MM/yyyy HH:mm' }}
                @if (h.description) { — {{ h.description }} }
              </li>
            }
          </ul>
        } @else {
          <p class="text-body-secondary mt-2 mb-0">Aucun historique</p>
        }
      </c-card-body>
    </c-card>
  }
  `,
  styles: []
})
export class InterventionsComponent implements OnInit {
  private service = inject(MaintenanceRequestService);

  interventions = signal<MaintenanceRequest[]>([]);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');
  formError = signal('');

  selected = signal<MaintenanceRequest | null>(null);

  // Filtres du tableau
  priority = signal<PriorityFilter>('ALL');
  status = signal<StatusFilter>('ALL');
  priorities: PriorityFilter[] = ['ALL', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
  statuses: StatusFilter[] = ['ALL', 'OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];

  // Formulaire de création
  priorityOptions: MaintenancePriority[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
  buildingId = signal<number | null>(null);
  formPriority = signal<MaintenancePriority>('MEDIUM');
  scheduledDate = signal<string>(new Date().toISOString().substring(0, 10));

  filtered = computed(() => {
    const p = this.priority();
    const s = this.status();
    return this.interventions()
      .filter(m => (p === 'ALL' || m.priority === p) && (s === 'ALL' || m.status === s))
      .sort((a, b) => this.compareIdDesc(a.id, b.id));
  });

  private compareIdDesc(a: string | number, b: string | number): number {
    const na = Number(a);
    const nb = Number(b);
    if (!Number.isNaN(na) && !Number.isNaN(nb)) {
      return nb - na;
    }
    return String(b).localeCompare(String(a));
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.getAll().subscribe({
      next: data => {
        this.interventions.set(data);
        this.loading.set(false);
      },
      error: err => {
        this.error.set('Gateway injoignable (' + err.status + ')');
        this.loading.set(false);
      }
    });
  }

  priorityColor(p?: MaintenancePriority): string {
    const map: Record<string, string> = { CRITICAL: 'danger', HIGH: 'warning', MEDIUM: 'info', LOW: 'success' };
    return map[p ?? ''] ?? 'secondary';
  }

  statusColor(s?: MaintenanceStatus): string {
    const map: Record<string, string> = {
      COMPLETED: 'success', IN_PROGRESS: 'warning', ASSIGNED: 'primary', OPEN: 'secondary', CANCELLED: 'danger'
    };
    return map[s ?? ''] ?? 'secondary';
  }

  onBuildingInput(value: string): void {
    this.buildingId.set(value === '' ? null : Number(value));
  }

  isBuildingValid(): boolean {
    const id = this.buildingId();
    return id !== null && Number.isInteger(id) && id >= 1;
  }

  create(): void {
    this.message.set('');
    this.formError.set('');

    if (!this.isBuildingValid()) {
      this.formError.set('Le bâtiment est obligatoire (entier ≥ 1).');
      return;
    }
    if (!this.scheduledDate()) {
      this.formError.set('La date prévue est obligatoire.');
      return;
    }

    this.saving.set(true);
    this.service.create({
      buildingId: this.buildingId()!,
      priority: this.formPriority(),
      scheduledDate: this.scheduledDate()
    }).subscribe({
      next: () => {
        this.saving.set(false);
        this.message.set('Intervention créée avec succès');
        this.buildingId.set(null);
        this.formPriority.set('MEDIUM');
        this.scheduledDate.set(new Date().toISOString().substring(0, 10));
        this.load();
      },
      error: err => {
        this.saving.set(false);
        this.formError.set('Création impossible (' + err.status + ')');
      }
    });
  }

  viewDetails(m: MaintenanceRequest): void {
    this.selected.set(m);
  }
}
