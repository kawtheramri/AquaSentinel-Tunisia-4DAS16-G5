import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { EMPTY, timer } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { MaintenanceRequest, MaintenanceStatus } from './maintenance-request.model';
import { describeError, MaintenanceRequestService } from './maintenance-request.service';

type HighlightKind = 'new' | 'status';

interface ChangeLogEntry {
  id: number;
  type: HighlightKind;
  at: Date;
  previousStatus?: MaintenanceStatus;
  currentStatus: MaintenanceStatus;
}

interface EventGuide {
  event: string;
  effect: string;
  manipulation: string;
}

@Component({
  selector: 'app-interventions-suivi',
  standalone: true,
  imports: [
    DatePipe,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, BadgeComponent, ButtonDirective
  ],
  template: `
    <c-card class="mb-4">
      <c-card-header class="d-flex flex-wrap align-items-center justify-content-between gap-2">
        <div>
          <strong>Suivi asynchrone</strong>
          <div class="small text-body-secondary">Le front ne communique pas avec RabbitMQ : il observe GET /api/maintenance-requests toutes les 3 secondes.</div>
        </div>
        <div class="d-flex align-items-center gap-2">
          @if (loading()) { <span class="small text-body-secondary">Actualisation…</span> }
          <button cButton size="sm" color="info" (click)="refresh()" [disabled]="loading()">Actualiser</button>
        </div>
      </c-card-header>
      <c-card-body>
        @if (error()) {
          <div class="alert alert-danger" role="alert">{{ error() }}</div>
        }
        <div class="d-flex flex-wrap align-items-center gap-3 mb-3 small">
          <span><span class="legend-dot legend-new"></span> nouvelle demande détectée</span>
          <span><span class="legend-dot legend-status"></span> changement de statut détecté</span>
          <span class="text-body-secondary">Dernière interrogation : {{ lastRefresh() ? (lastRefresh() | date:'dd/MM/yyyy HH:mm:ss') : '—' }}</span>
        </div>

        <table cTable hover align="middle" responsive>
          <thead>
            <tr><th>ID</th><th>Bâtiment</th><th>Priorité</th><th>Statut</th><th>Date prévue</th><th>Observation</th></tr>
          </thead>
          <tbody>
            @for (request of requests(); track request.id) {
              <tr [class.table-success]="highlightFor(request.id) === 'new'" [class.table-warning]="highlightFor(request.id) === 'status'">
                <td>#{{ request.id }}</td>
                <td>{{ request.buildingId }}</td>
                <td><c-badge [color]="priorityColor(request.priority)">{{ request.priority }}</c-badge></td>
                <td><c-badge [color]="statusColor(request.status)" textColor="white">{{ request.status }}</c-badge></td>
                <td>{{ request.scheduledDate || '—' }}</td>
                <td class="small">
                  @if (highlightFor(request.id) === 'new') {
                    <span class="text-success fw-semibold">Nouvelle demande</span>
                  } @else if (highlightFor(request.id) === 'status') {
                    <span class="text-warning-emphasis fw-semibold">Statut modifié : {{ previousStatusFor(request.id) }} → {{ request.status }}</span>
                  } @else {
                    <span class="text-body-secondary">Aucun changement depuis le dernier relevé</span>
                  }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="text-center text-body-secondary py-4">{{ loading() ? 'Chargement…' : 'Aucune demande à surveiller' }}</td></tr>
            }
          </tbody>
        </table>

        <div class="row g-4 mt-1">
          <div class="col-lg-7">
            <c-card class="h-100">
              <c-card-header><strong>Événements et effets visibles</strong></c-card-header>
              <c-card-body>
                <div class="vstack gap-3">
                  @for (guide of eventGuides; track guide.event) {
                    <div class="border-start border-3 ps-3">
                      <div><c-badge color="dark" textColor="white">{{ guide.event }}</c-badge></div>
                      <div class="mt-1"><strong>Effet attendu :</strong> {{ guide.effect }}</div>
                      <div class="small text-body-secondary mt-1"><strong>Manipulation :</strong> {{ guide.manipulation }}</div>
                    </div>
                  }
                </div>
              </c-card-body>
            </c-card>
          </div>

          <div class="col-lg-5">
            <c-card class="h-100">
              <c-card-header><strong>Derniers changements détectés</strong></c-card-header>
              <c-card-body>
                <ul class="list-group list-group-flush">
                  @for (entry of changeLog(); track entry.at.getTime() + '-' + entry.id) {
                    <li class="list-group-item px-0">
                      <span class="small text-body-secondary">{{ entry.at | date:'HH:mm:ss' }}</span>
                      — Demande #{{ entry.id }} :
                      @if (entry.type === 'new') {
                        <span class="text-success fw-semibold">nouvelle demande ({{ entry.currentStatus }})</span>
                      } @else {
                        <span class="text-warning-emphasis fw-semibold">{{ entry.previousStatus }} → {{ entry.currentStatus }}</span>
                      }
                    </li>
                  } @empty {
                    <li class="list-group-item px-0 text-body-secondary">Les changements apparaîtront après une actualisation suivante.</li>
                  }
                </ul>
              </c-card-body>
            </c-card>
          </div>
        </div>
      </c-card-body>
    </c-card>
  `,
  styles: `
    .legend-dot { display: inline-block; width: .7rem; height: .7rem; margin-right: .25rem; border-radius: 50%; }
    .legend-new { background: var(--cui-success); }
    .legend-status { background: var(--cui-warning); }
  `
})
export class SuiviComponent implements OnInit {
  private readonly service = inject(MaintenanceRequestService);
  private readonly destroyRef = inject(DestroyRef);
  private previousSnapshot = new Map<number, MaintenanceStatus>();
  private initialized = false;

  requests = signal<MaintenanceRequest[]>([]);
  loading = signal(false);
  error = signal('');
  lastRefresh = signal<Date | null>(null);
  highlights = signal<Record<number, HighlightKind>>({});
  previousStatuses = signal<Record<number, MaintenanceStatus>>({});
  changeLog = signal<ChangeLogEntry[]>([]);

  readonly eventGuides: EventGuide[] = [
    {
      event: 'leak.alert.confirmed',
      effect: 'Une nouvelle demande d’intervention peut apparaître, créée à partir de la fuite confirmée.',
      manipulation: 'Dans la page Fuites, utilisez « Confirmer » sur une fuite NEW : le front appelle POST /api/leaks/&#123;id&#125;/confirm. Cette page détectera l’apparition de la demande.'
    },
    {
      event: 'part.restocked',
      effect: 'Une demande WAITING_PART peut repasser à OPEN ou ASSIGNED après réservation des pièces disponibles.',
      manipulation: 'Aucune commande RabbitMQ n’est exposée ici. Réapprovisionnez la pièce dans le service de pièces, puis observez le changement de statut.'
    },
    {
      event: 'user.technician.unavailable',
      effect: 'Une demande ASSIGNED peut revenir à OPEN et être réaffectée ; une demande IN_PROGRESS peut être marquée « à réaffecter ».',
      manipulation: 'Aucune commande n’est exposée dans Interventions. Déclarez l’indisponibilité du technicien depuis la fonctionnalité Utilisateurs, puis observez la demande.'
    },
    {
      event: 'intervention.completed',
      effect: 'La demande devient COMPLETED ; le rapport et les coûts sont mis à jour.',
      manipulation: 'Utilisez « Clôturer » dans Fonctions à tester uniquement sur une demande IN_PROGRESS. Cette page observera le statut COMPLETED.'
    },
    {
      event: 'intervention.reassigned',
      effect: 'Le technicien peut changer, la demande peut revenir à OPEN, ou l’indicateur de réaffectation peut apparaître.',
      manipulation: 'Cet événement résulte de l’indisponibilité d’un technicien ; aucune publication RabbitMQ directe n’est disponible dans cette page.'
    },
    {
      event: 'intervention.ready',
      effect: 'Après disponibilité des pièces et affectation, l’intervention est signalée prête ; le statut observé reste généralement ASSIGNED.',
      manipulation: 'Réapprovisionnez une pièce attendue puis laissez le traitement asynchrone réserver les pièces. Le front observe le statut et les pièces, pas RabbitMQ directement.'
    }
  ];

  ngOnInit(): void {
    timer(0, 3000).pipe(
      switchMap(() => {
        this.loading.set(true);
        return this.service.getAll().pipe(
          catchError(err => {
            this.error.set(describeError(err));
            this.loading.set(false);
            return EMPTY;
          })
        );
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(requests => this.applySnapshot(requests));
  }

  refresh(): void {
    this.loading.set(true);
    this.service.getAll().subscribe({
      next: requests => this.applySnapshot(requests),
      error: err => { this.error.set(describeError(err)); this.loading.set(false); }
    });
  }

  highlightFor(id: number): HighlightKind | undefined {
    return this.highlights()[id];
  }

  previousStatusFor(id: number): MaintenanceStatus | string {
    return this.previousStatuses()[id] ?? '—';
  }

  statusColor(status: MaintenanceStatus): string {
    return {
      OPEN: 'primary', ASSIGNED: 'info', IN_PROGRESS: 'warning',
      WAITING_PART: 'secondary', COMPLETED: 'success', CANCELLED: 'dark'
    }[status];
  }

  priorityColor(priority: MaintenanceRequest['priority']): string {
    return { LOW: 'success', MEDIUM: 'info', HIGH: 'warning', CRITICAL: 'danger' }[priority];
  }

  private applySnapshot(requests: MaintenanceRequest[]): void {
    const nextSnapshot = new Map(requests.map(request => [request.id, request.status]));
    const nextHighlights: Record<number, HighlightKind> = {};
    const nextPreviousStatuses: Record<number, MaintenanceStatus> = {};
    const changes: ChangeLogEntry[] = [];

    if (this.initialized) {
      for (const request of requests) {
        const previousStatus = this.previousSnapshot.get(request.id);
        if (previousStatus === undefined) {
          nextHighlights[request.id] = 'new';
          changes.push({ id: request.id, type: 'new', at: new Date(), currentStatus: request.status });
        } else if (previousStatus !== request.status) {
          nextHighlights[request.id] = 'status';
          nextPreviousStatuses[request.id] = previousStatus;
          changes.push({ id: request.id, type: 'status', at: new Date(), previousStatus, currentStatus: request.status });
        }
      }
    }

    this.requests.set([...requests].sort((left, right) => right.id - left.id));
    this.highlights.set(nextHighlights);
    this.previousStatuses.set(nextPreviousStatuses);
    if (changes.length) this.changeLog.update(log => [...changes, ...log].slice(0, 12));
    this.previousSnapshot = nextSnapshot;
    this.initialized = true;
    this.error.set('');
    this.lastRefresh.set(new Date());
    this.loading.set(false);
  }
}