import { DecimalPipe } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { Leak } from '../fuites/leak.model';
import { LeakService } from '../fuites/leak.service';
import {
  AssignmentResult, CompleteInterventionDTO, EstimateRequest, EstimateResponse,
  MaintenanceRequest, ReservationResult
} from './maintenance-request.model';
import { describeError, MaintenanceRequestService } from './maintenance-request.service';

interface TestScenario {
  id: string;
  label: string;
  expectedResult: string;
}

@Component({
  selector: 'app-interventions-fonctions',
  standalone: true,
  imports: [
    DecimalPipe, FormsModule,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, ButtonDirective
  ],
  template: `
    <c-card class="mb-4">
      <c-card-header class="d-flex justify-content-between align-items-center">
        <div>
          <strong>Fonctions à tester</strong>
          <div class="small text-body-secondary">Cinq fonctions de l’API d’interventions, avec résultat et erreur du backend</div>
        </div>
        <button cButton size="sm" color="info" (click)="reloadData()" [disabled]="loadingDemandes() || loadingLeaks()">Actualiser</button>
      </c-card-header>
      <c-card-body>
        @if (loadError()) {
          <div class="alert alert-danger" role="alert">{{ loadError() }}</div>
        }

        <div class="row g-3 align-items-end mb-4">
          <div class="col-md-5">
            <label class="form-label" for="f-request">Demande</label>
            <select id="f-request" name="requestId" class="form-select"
                    [ngModel]="selectedRequestId()" (ngModelChange)="selectedRequestId.set($event); onRequestChange()">
              <option [ngValue]="null">— Choisir une demande —</option>
              @for (request of demandes(); track request.id) {
                <option [ngValue]="request.id">#{{ request.id }} — Bâtiment {{ request.buildingId }} — {{ request.status }}</option>
              }
            </select>
          </div>
          @if (loadingDemandes()) {
            <div class="col-auto small text-body-secondary">Chargement des demandes…</div>
          }
        </div>

        @if (!selectedRequestId()) {
          <div class="text-body-secondary">Sélectionnez une demande pour tester les fonctions associées.</div>
        } @else {
          <div class="row g-3">
            <div class="col-md-6">
              <c-card class="h-100">
                <c-card-header>
                  <strong>1. Affecter automatiquement</strong>
                  <div class="small text-body-secondary">POST /&#123;id&#125;/assign — statut OPEN requis, sans corps</div>
                </c-card-header>
                <c-card-body>
                  <button cButton color="primary" (click)="runAssign()" [disabled]="!canAssign() || savingAssign()">
                    {{ savingAssign() ? 'Envoi…' : 'Affecter' }}
                  </button>
                  @if (!canAssign()) {
                    <div class="mt-2 small text-body-secondary">Cette fonction est disponible uniquement pour une demande OPEN.</div>
                  }
                  @if (assignResult()) {
                    <div class="mt-3 p-3 bg-light rounded">
                      <strong>Résultat :</strong> {{ assignResult()!.technicianName }} (ID {{ assignResult()!.technicianId }}) — statut {{ assignResult()!.status }}
                    </div>
                  }
                  @if (errorAssign()) { <div class="mt-3 alert alert-danger mb-0">{{ errorAssign() }}</div> }
                </c-card-body>
              </c-card>
            </div>

            <div class="col-md-6">
              <c-card class="h-100">
                <c-card-header>
                  <strong>2. Estimer coût et délai</strong>
                  <div class="small text-body-secondary">POST /&#123;id&#125;/estimate — pièce et heures facultatives</div>
                </c-card-header>
                <c-card-body>
                  <div class="row g-2 mb-3">
                    <div class="col-md-6">
                      <label class="form-label small" for="f-est-ref">Référence pièce</label>
                      <input id="f-est-ref" name="estPartReference" type="text" class="form-control form-control-sm"
                             [ngModel]="estPartReference()" (ngModelChange)="estPartReference.set($event)" />
                    </div>
                    <div class="col-md-3">
                      <label class="form-label small" for="f-est-qty">Quantité</label>
                      <input id="f-est-qty" name="estQuantity" type="number" min="1" class="form-control form-control-sm"
                             [ngModel]="estQuantity()" (ngModelChange)="estQuantity.set($event)" />
                    </div>
                    <div class="col-md-3">
                      <label class="form-label small" for="f-est-hours">Heures</label>
                      <input id="f-est-hours" name="estHours" type="number" min="0" step="any" class="form-control form-control-sm"
                             [ngModel]="estHours()" (ngModelChange)="estHours.set($event)" />
                    </div>
                  </div>
                  <button cButton color="primary" (click)="runEstimate()" [disabled]="savingEstimate()">
                    {{ savingEstimate() ? 'Envoi…' : 'Estimer' }}
                  </button>
                  @if (estimateResult(); as estimate) {
                    <div class="mt-3 p-3 bg-light rounded">
                      <div><strong>Coût main-d’œuvre :</strong> {{ estimate.laborCost | number:'1.2-2' }}</div>
                      <div><strong>Coût pièces :</strong> {{ estimate.partsCost | number:'1.2-2' }}</div>
                      <div><strong>Majoration urgence :</strong> {{ estimate.urgencySurcharge | number:'1.2-2' }}</div>
                      <div><strong>Total :</strong> {{ estimate.total | number:'1.2-2' }}</div>
                      <div><strong>Début le plus tôt :</strong> {{ estimate.earliestStartDate || '—' }}</div>
                      <div><strong>SLA dépassé :</strong> {{ estimate.slaBreached ? 'Oui' : 'Non' }}</div>
                      @if (estimate.warnings.length) {
                        <div class="mt-2"><strong>Avertissements :</strong></div>
                        <ul class="mb-0 small">
                          @for (warning of estimate.warnings; track warning.code + warning.partReference) {
                            <li>{{ warning.message }}</li>
                          }
                        </ul>
                      }
                    </div>
                  }
                  @if (errorEstimate()) { <div class="mt-3 alert alert-danger mb-0">{{ errorEstimate() }}</div> }
                </c-card-body>
              </c-card>
            </div>

            <div class="col-md-6">
              <c-card class="h-100">
                <c-card-header>
                  <strong>3. Réserver des pièces</strong>
                  <div class="small text-body-secondary">POST /&#123;id&#125;/reserve-parts — 409 stock insuffisant, 503 service indisponible</div>
                </c-card-header>
                <c-card-body>
                  <div class="row g-2 mb-3">
                    <div class="col-md-8">
                      <label class="form-label small" for="f-res-ref">Référence pièce</label>
                      <input id="f-res-ref" name="resPartReference" type="text" class="form-control form-control-sm"
                             [ngModel]="resPartReference()" (ngModelChange)="resPartReference.set($event)" />
                    </div>
                    <div class="col-md-4">
                      <label class="form-label small" for="f-res-qty">Quantité</label>
                      <input id="f-res-qty" name="resQuantity" type="number" min="1" class="form-control form-control-sm"
                             [ngModel]="resQuantity()" (ngModelChange)="resQuantity.set($event)" />
                    </div>
                  </div>
                  <button cButton color="primary" (click)="runReserve()" [disabled]="savingReserve()">
                    {{ savingReserve() ? 'Envoi…' : 'Réserver' }}
                  </button>
                  @if (reserveResult(); as reservation) {
                    <div class="mt-3 p-3 bg-light rounded">
                      <strong>Statut :</strong> {{ reservation.status }} — <strong>Coût pièces :</strong> {{ reservation.partsCost | number:'1.2-2' }}
                    </div>
                  }
                  @if (errorReserve()) { <div class="mt-3 alert alert-danger mb-0">{{ errorReserve() }}</div> }
                </c-card-body>
              </c-card>
            </div>

            <div class="col-md-6">
              <c-card class="h-100">
                <c-card-header>
                  <strong>4. Clôturer l’intervention</strong>
                  <div class="small text-body-secondary">POST /&#123;id&#125;/complete — seulement si le statut est IN_PROGRESS</div>
                </c-card-header>
                <c-card-body>
                  <div class="row g-2 mb-3">
                    <div class="col-md-4">
                      <label class="form-label small" for="f-com-result">Résultat</label>
                      <select id="f-com-result" name="comResult" class="form-select form-select-sm"
                              [ngModel]="comResult()" (ngModelChange)="comResult.set($event)">
                        <option value="SUCCESS">SUCCESS</option>
                        <option value="FAILED">FAILED</option>
                      </select>
                    </div>
                    <div class="col-md-4">
                      <label class="form-label small" for="f-com-duration">Durée (h)</label>
                      <input id="f-com-duration" name="comDuration" type="number" min="0" step="any" class="form-control form-control-sm"
                             [ngModel]="comDuration()" (ngModelChange)="comDuration.set($event)" />
                    </div>
                    <div class="col-md-4">
                      <label class="form-label small" for="f-com-labor">Coût main-d’œuvre</label>
                      <input id="f-com-labor" name="comLaborCost" type="number" min="0" step="any" class="form-control form-control-sm"
                             [ngModel]="comLaborCost()" (ngModelChange)="comLaborCost.set($event)" />
                    </div>
                  </div>
                  <div class="mb-3">
                    <label class="form-label small" for="f-com-notes">Notes</label>
                    <input id="f-com-notes" name="comNotes" type="text" class="form-control form-control-sm"
                           [ngModel]="comNotes()" (ngModelChange)="comNotes.set($event)" />
                  </div>
                  <button cButton color="primary" (click)="runComplete()" [disabled]="!canComplete() || savingComplete()"
                          [attr.title]="!canComplete() ? 'Aucune transition vers IN_PROGRESS n’existe côté API' : null">
                    {{ savingComplete() ? 'Envoi…' : 'Clôturer' }}
                  </button>
                  @if (!canComplete()) {
                    <div class="mt-2 small text-body-secondary">Aucune transition vers IN_PROGRESS n’existe côté API</div>
                  }
                  @if (completeResult(); as completed) {
                    <div class="mt-3 p-3 bg-light rounded">
                      <strong>Statut :</strong> {{ completed.status }} — <strong>Coût total :</strong>
                      {{ ((completed.laborCost ?? 0) + (completed.partsCost ?? 0)) | number:'1.2-2' }}
                    </div>
                  }
                  @if (errorComplete()) { <div class="mt-3 alert alert-danger mb-0">{{ errorComplete() }}</div> }
                </c-card-body>
              </c-card>
            </div>

            <div class="col-md-6">
              <c-card class="h-100">
                <c-card-header>
                  <strong>5. Créer depuis une alerte</strong>
                  <div class="small text-body-secondary">POST /from-alert/&#123;leakDetectionId&#125; — alerte VERIFIED uniquement</div>
                </c-card-header>
                <c-card-body>
                  <div class="mb-3">
                    <label class="form-label small" for="f-alert-leak">Alerte de fuite VERIFIED</label>
                    <select id="f-alert-leak" name="selectedLeakId" class="form-select form-select-sm"
                            [ngModel]="selectedLeakId()" (ngModelChange)="selectedLeakId.set($event)">
                      <option value="">— Choisir une alerte —</option>
                      @for (leak of verifiedLeaks(); track leak.id) {
                        <option [value]="leak.id">{{ leak.id }} — Bâtiment {{ leak.buildingId }}</option>
                      } @empty {
                        <option value="" disabled>Aucune fuite VERIFIED disponible</option>
                      }
                    </select>
                  </div>
                  <button cButton color="primary" (click)="runFromAlert()" [disabled]="!selectedLeakId() || savingFromAlert()">
                    {{ savingFromAlert() ? 'Envoi…' : 'Créer depuis l’alerte' }}
                  </button>
                  @if (fromAlertResult(); as request) {
                    <div class="mt-3 p-3 bg-light rounded">
                      <strong>Demande créée :</strong> #{{ request.id }} — {{ request.status }}
                    </div>
                  }
                  @if (errorFromAlert()) { <div class="mt-3 alert alert-danger mb-0">{{ errorFromAlert() }}</div> }
                </c-card-body>
              </c-card>
            </div>
          </div>

          <c-card class="mt-4">
            <c-card-header><strong>Scénarios de test</strong></c-card-header>
            <c-card-body>
              <table cTable hover align="middle" responsive>
                <thead>
                  <tr><th>Scénario</th><th>Résultat attendu</th><th class="text-center">Validé</th></tr>
                </thead>
                <tbody>
                  @for (scenario of scenarios; track scenario.id) {
                    <tr>
                      <td>{{ scenario.label }}</td>
                      <td class="small">{{ scenario.expectedResult }}</td>
                      <td class="text-center">
                        <input type="checkbox" [checked]="isScenarioDone(scenario.id)" (change)="toggleScenario(scenario.id)" [attr.aria-label]="'Valider : ' + scenario.label" />
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </c-card-body>
          </c-card>
        }
      </c-card-body>
    </c-card>
  `,
  styles: []
})
export class FonctionsComponent implements OnInit {
  private readonly maintenanceService = inject(MaintenanceRequestService);
  private readonly leakService = inject(LeakService);

  demandes = signal<MaintenanceRequest[]>([]);
  verifiedLeaks = signal<Leak[]>([]);
  selectedRequestId = signal<number | null>(null);
  selectedLeakId = signal('');
  loadingDemandes = signal(false);
  loadingLeaks = signal(false);
  loadError = signal('');

  savingAssign = signal(false);
  assignResult = signal<AssignmentResult | null>(null);
  errorAssign = signal('');
  savingEstimate = signal(false);
  estimateResult = signal<EstimateResponse | null>(null);
  errorEstimate = signal('');
  estPartReference = signal('');
  estQuantity = signal<number | null>(null);
  estHours = signal<number | null>(null);
  savingReserve = signal(false);
  reserveResult = signal<ReservationResult | null>(null);
  errorReserve = signal('');
  resPartReference = signal('');
  resQuantity = signal<number | null>(null);
  savingComplete = signal(false);
  completeResult = signal<MaintenanceRequest | null>(null);
  errorComplete = signal('');
  comResult = signal<'SUCCESS' | 'FAILED'>('SUCCESS');
  comDuration = signal<number | null>(null);
  comLaborCost = signal<number | null>(null);
  comNotes = signal('');
  savingFromAlert = signal(false);
  fromAlertResult = signal<MaintenanceRequest | null>(null);
  errorFromAlert = signal('');
  scenarioDone = signal<Record<string, boolean>>({});

  readonly scenarios: TestScenario[] = [
    { id: 'create', label: 'Création d’une demande', expectedResult: 'La demande est créée et apparaît dans la liste.' },
    { id: 'update', label: 'Modification d’une demande', expectedResult: 'Les champs modifiés sont retournés par le PUT et visibles dans le détail.' },
    { id: 'delete', label: 'Suppression d’une demande', expectedResult: 'Après confirmation intégrée, la demande disparaît de la liste.' },
    { id: 'assign', label: 'Affectation automatique', expectedResult: 'Une demande OPEN reçoit un technicien et passe à ASSIGNED, ou retourne l’erreur backend.' },
    { id: 'estimate', label: 'Estimation coût et délai', expectedResult: 'Les coûts, la date, le SLA et les avertissements sont affichés.' },
    { id: 'reserve-success', label: 'Réservation de pièces réussie', expectedResult: 'Le statut et le coût des pièces sont retournés quand le stock est suffisant.' },
    { id: 'reserve-fail', label: 'Réservation de pièces en échec', expectedResult: 'Une erreur 409 est affichée lorsque le stock est insuffisant.' },
    { id: 'from-alert', label: 'Création depuis une alerte VERIFIED', expectedResult: 'Une demande est créée, ou l’erreur 404, 409 ou 422 retournée par le backend est affichée.' },
    { id: 'complete-disabled', label: 'Clôture désactivée', expectedResult: 'Hors statut IN_PROGRESS, le bouton est désactivé avec l’infobulle prévue.' }
  ];

  ngOnInit(): void { this.reloadData(); }

  reloadData(): void {
    this.loadDemandes();
    this.loadVerifiedLeaks();
  }

  onRequestChange(): void {
    this.assignResult.set(null);
    this.errorAssign.set('');
    this.estimateResult.set(null);
    this.errorEstimate.set('');
    this.reserveResult.set(null);
    this.errorReserve.set('');
    this.completeResult.set(null);
    this.errorComplete.set('');
  }

  canAssign(): boolean { return this.currentRequest()?.status === 'OPEN'; }
  canComplete(): boolean { return this.currentRequest()?.status === 'IN_PROGRESS'; }

  runAssign(): void {
    const requestId = this.selectedRequestId();
    if (!requestId || !this.canAssign()) return;
    this.errorAssign.set(''); this.assignResult.set(null); this.savingAssign.set(true);
    this.maintenanceService.assign(requestId).subscribe({
      next: result => { this.assignResult.set(result); this.savingAssign.set(false); this.loadDemandes(); },
      error: err => { this.errorAssign.set(describeError(err)); this.savingAssign.set(false); }
    });
  }

  runEstimate(): void {
    const requestId = this.selectedRequestId();
    const reference = this.estPartReference().trim();
    const quantity = this.estQuantity();
    const hours = this.estHours();
    if (!requestId) return;
    this.errorEstimate.set(''); this.estimateResult.set(null);
    if ((reference && (quantity === null || quantity < 1)) || (!reference && quantity !== null)) {
      this.errorEstimate.set('Pour estimer une pièce, renseignez sa référence et une quantité ≥ 1.'); return;
    }
    if (hours !== null && hours < 0) { this.errorEstimate.set('Les heures estimées doivent être ≥ 0.'); return; }
    const input: EstimateRequest = {};
    if (reference && quantity !== null) input.parts = [{ partReference: reference, quantity }];
    if (hours !== null) input.estimatedHours = hours;
    this.savingEstimate.set(true);
    this.maintenanceService.estimate(requestId, input).subscribe({
      next: result => { this.estimateResult.set(result); this.savingEstimate.set(false); },
      error: err => { this.errorEstimate.set(describeError(err)); this.savingEstimate.set(false); }
    });
  }

  runReserve(): void {
    const requestId = this.selectedRequestId();
    const reference = this.resPartReference().trim();
    const quantity = this.resQuantity();
    this.errorReserve.set(''); this.reserveResult.set(null);
    if (!requestId || !reference || quantity === null || quantity < 1) {
      this.errorReserve.set('La référence de pièce et une quantité ≥ 1 sont obligatoires.'); return;
    }
    this.savingReserve.set(true);
    this.maintenanceService.reserveParts(requestId, [{ partReference: reference, quantity }]).subscribe({
      next: result => { this.reserveResult.set(result); this.savingReserve.set(false); this.loadDemandes(); },
      error: err => { this.errorReserve.set(describeError(err)); this.savingReserve.set(false); }
    });
  }

  runComplete(): void {
    const requestId = this.selectedRequestId();
    const duration = this.comDuration();
    const laborCost = this.comLaborCost();
    if (!requestId || !this.canComplete()) return;
    this.errorComplete.set(''); this.completeResult.set(null);
    if (duration === null || duration < 0) { this.errorComplete.set('La durée réelle est obligatoire et doit être ≥ 0.'); return; }
    if (laborCost !== null && laborCost < 0) { this.errorComplete.set('Le coût de main-d’œuvre doit être ≥ 0.'); return; }
    const payload: CompleteInterventionDTO = {
      result: this.comResult(), actualDurationHours: duration,
      notes: this.comNotes().trim() || null, laborCost
    };
    this.savingComplete.set(true);
    this.maintenanceService.complete(requestId, payload).subscribe({
      next: result => { this.completeResult.set(result); this.savingComplete.set(false); this.loadDemandes(); },
      error: err => { this.errorComplete.set(describeError(err)); this.savingComplete.set(false); }
    });
  }

  runFromAlert(): void {
    const leakId = this.selectedLeakId();
    if (!leakId) return;
    this.errorFromAlert.set(''); this.fromAlertResult.set(null); this.savingFromAlert.set(true);
    this.maintenanceService.fromAlert(leakId).subscribe({
      next: result => { this.fromAlertResult.set(result); this.savingFromAlert.set(false); this.loadDemandes(); this.loadVerifiedLeaks(); },
      error: err => { this.errorFromAlert.set(describeError(err)); this.savingFromAlert.set(false); }
    });
  }

  isScenarioDone(id: string): boolean { return this.scenarioDone()[id] === true; }
  toggleScenario(id: string): void { this.scenarioDone.update(done => ({ ...done, [id]: !done[id] })); }

  private loadDemandes(): void {
    this.loadingDemandes.set(true); this.loadError.set('');
    this.maintenanceService.getAll().subscribe({
      next: requests => {
        this.demandes.set(requests);
        if (this.selectedRequestId() !== null && !requests.some(request => request.id === this.selectedRequestId())) {
          this.selectedRequestId.set(null); this.onRequestChange();
        }
        this.loadingDemandes.set(false);
      },
      error: err => { this.loadError.set(describeError(err)); this.loadingDemandes.set(false); }
    });
  }

  private loadVerifiedLeaks(): void {
    this.loadingLeaks.set(true);
    this.leakService.getAll().subscribe({
      next: leaks => {
        const verified = leaks.filter(leak => leak.status === 'VERIFIED');
        this.verifiedLeaks.set(verified);
        if (this.selectedLeakId() && !verified.some(leak => leak.id === this.selectedLeakId())) this.selectedLeakId.set('');
        this.loadingLeaks.set(false);
      },
      error: err => { this.loadError.set(describeError(err)); this.loadingLeaks.set(false); }
    });
  }

  private currentRequest(): MaintenanceRequest | null {
    return this.demandes().find(request => request.id === this.selectedRequestId()) ?? null;
  }
}