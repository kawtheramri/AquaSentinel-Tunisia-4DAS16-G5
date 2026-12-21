import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import {
  BadgeComponent,
  ButtonDirective,
  CardBodyComponent,
  CardComponent,
  CardHeaderComponent,
  TableDirective
} from '@coreui/angular';
import { UserService } from './user.service';
import {
  Availability, PerformanceReport, Recommendation, RoleName, User, UserStatus, Workload
} from './user.model';

type RoleFilter = RoleName | 'ALL';
type StatusFilter = UserStatus | 'ALL';

@Component({
  selector: 'app-utilisateurs',
  standalone: true,
  imports: [
    DatePipe, DecimalPipe,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    TableDirective, BadgeComponent, ButtonDirective
  ],
  template: `
  <!-- ===== Création ===== -->
  <c-card class="mb-4">
    <c-card-header><strong>Nouvel utilisateur</strong></c-card-header>
    <c-card-body>
      <div class="row g-3 align-items-end">
        <div class="col-md-2"><label class="form-label">Prénom</label>
          <input class="form-control" [value]="firstName()" (input)="firstName.set($any($event.target).value)" /></div>
        <div class="col-md-2"><label class="form-label">Nom</label>
          <input class="form-control" [value]="lastName()" (input)="lastName.set($any($event.target).value)" /></div>
        <div class="col-md-3"><label class="form-label">E-mail</label>
          <input type="email" class="form-control" [value]="email()" (input)="email.set($any($event.target).value)" /></div>
        <div class="col-md-2"><label class="form-label">Mot de passe</label>
          <input type="password" class="form-control" [value]="password()" (input)="password.set($any($event.target).value)" /></div>
        <div class="col-md-3"><label class="form-label">Rôle</label>
          <select class="form-select" (change)="formRole.set($any($event.target).value)">
            @for (r of roleOptions; track r) { <option [value]="r" [selected]="r === formRole()">{{ r }}</option> }
          </select></div>
        @if (formRole() === 'TECHNICIAN') {
          <div class="col-md-3"><label class="form-label">Spécialité</label>
            <input class="form-control" placeholder="Plomberie" [value]="speciality()" (input)="speciality.set($any($event.target).value)" /></div>
          <div class="col-md-3"><label class="form-label">Zone</label>
            <input class="form-control" placeholder="Tunis" [value]="zone()" (input)="zone.set($any($event.target).value)" /></div>
        }
        <div class="col-md-2">
          <button cButton color="primary" [disabled]="saving()" (click)="create()">{{ saving() ? 'Envoi…' : 'Créer' }}</button>
        </div>
      </div>
      @if (formError()) { <div class="alert alert-warning mt-3 mb-0">{{ formError() }}</div> }
    </c-card-body>
  </c-card>

  <!-- ===== Liste ===== -->
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Utilisateurs</strong>
        <div class="small text-body-secondary">GET /api/users via la Gateway</div>
      </div>
      <div class="d-flex gap-2">
        <select class="form-select form-select-sm" (change)="role.set($any($event.target).value); load()">
          @for (r of roles; track r) { <option [value]="r" [selected]="r === role()">{{ r === 'ALL' ? 'Tous rôles' : r }}</option> }
        </select>
        <select class="form-select form-select-sm" (change)="status.set($any($event.target).value); load()">
          @for (s of statuses; track s) { <option [value]="s" [selected]="s === status()">{{ s === 'ALL' ? 'Tous statuts' : s }}</option> }
        </select>
        <button cButton size="sm" color="success" (click)="load()">↻</button>
      </div>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success">{{ message() }}</div> }
      <table cTable hover align="middle" responsive>
        <thead>
          <tr><th>ID</th><th>Nom</th><th>E-mail</th><th>Rôle</th><th>Statut</th><th>Technicien</th><th>Créé le</th><th class="text-end">Actions</th></tr>
        </thead>
        <tbody>
          @for (u of users(); track u.id) {
            <tr>
              <td>{{ u.id }}</td>
              <td>{{ u.firstName }} {{ u.lastName }}</td>
              <td>{{ u.email }}</td>
              <td><c-badge color="info">{{ u.role }}</c-badge></td>
              <td><c-badge [color]="statusColor(u.status)" textColor="white">{{ u.status }}</c-badge></td>
              <td>
                @if (u.technicianProfile; as t) {
                  <c-badge [color]="availabilityColor(t.availability)">{{ t.availability }}</c-badge>
                  <span class="small text-body-secondary ms-1">{{ t.speciality }} · {{ t.serviceZone }} · {{ t.completedInterventions ?? 0 }} terminée(s)</span>
                } @else { — }
              </td>
              <td>{{ u.createdAt | date:'dd/MM/yyyy' }}</td>
              <td class="text-end text-nowrap">
                @if (u.role === 'TECHNICIAN') {
                  <button cButton size="sm" color="secondary" variant="outline" class="me-1" (click)="openTechnician(u)">Détails</button>
                }
                @if (u.status === 'ACTIVE') {
                  <button cButton size="sm" color="danger" variant="outline" (click)="deactivate(u)">Désactiver</button>
                } @else {
                  <button cButton size="sm" color="success" variant="outline" (click)="reactivate(u)">Réactiver</button>
                }
              </td>
            </tr>
          } @empty {
            <tr><td colspan="8" class="text-center text-body-secondary py-4">{{ loading() ? 'Chargement…' : 'Aucun utilisateur' }}</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <!-- ===== Technicien sélectionné : S1 charge + S4 performance + congé (A2) ===== -->
  @if (selected(); as s) {
    <c-card class="mb-4">
      <c-card-header class="d-flex justify-content-between align-items-center">
        <strong>{{ s.firstName }} {{ s.lastName }} — technicien #{{ s.id }}</strong>
        <button cButton size="sm" color="secondary" variant="ghost" (click)="selected.set(null)">✕</button>
      </c-card-header>
      <c-card-body>
        <div class="row g-4">
          <div class="col-md-6">
            <h6>Charge de travail <span class="small text-body-secondary">(User + Maintenance)</span></h6>
            @if (workload(); as w) {
              <p class="mb-1">Niveau : <c-badge [color]="levelColor(w.workloadLevel)">{{ w.workloadLevel }}</c-badge> — score {{ w.workloadScore }}</p>
              <p class="mb-1">{{ w.activeInterventions }} active(s), {{ w.inProgress }} en cours, {{ w.overdue }} en retard</p>
              @if (w.nextScheduledDate) { <p class="mb-1">Prochaine : {{ w.nextScheduledDate | date:'dd/MM/yyyy' }}</p> }
              <div class="alert mb-0" [class.alert-warning]="!w.availabilityConsistent || w.overdue > 0" [class.alert-info]="w.availabilityConsistent && w.overdue === 0">{{ w.recommendation }}</div>
            } @else if (detailError()) { <div class="alert alert-danger">{{ detailError() }}</div> }
            @else { <p class="text-body-secondary">Chargement…</p> }
          </div>
          <div class="col-md-6">
            <h6>Performance <span class="small text-body-secondary">(Maintenance + Fuites + Bâtiments)</span></h6>
            @if (report(); as r) {
              <p class="mb-1">Badge : <c-badge color="primary">{{ r.badge }}</c-badge></p>
              <p class="mb-1">{{ r.completedInterventions }} intervention(s) terminée(s)
                @if (r.averageResolutionHours !== null && r.averageResolutionHours !== undefined) { — {{ r.averageResolutionHours | number:'1.0-1' }} h en moyenne }</p>
              <p class="mb-1">Eau économisée : <strong>{{ r.waterSavedM3PerDay | number:'1.0-2' }} m³/j</strong> ({{ r.waterSavedM3PerYear | number:'1.0-0' }} m³/an)</p>
              <p class="mb-1">Fuites critiques réparées : {{ r.criticalLeaksResolved }}</p>
              @if (r.buildingsServed.length) { <p class="mb-1 small">Bâtiments : {{ r.buildingsServed.join(', ') }}</p> }
              @if (r.degradedServices.length) { <p class="small text-warning mb-0">Mode dégradé : {{ r.degradedServices.join(', ') }}</p> }
            } @else if (!detailError()) { <p class="text-body-secondary">Chargement…</p> }
          </div>
        </div>
        <hr />
        <h6>Déclarer un congé <span class="small text-body-secondary">(événement RabbitMQ → Maintenance réaffecte)</span></h6>
        <div class="row g-2 align-items-end">
          <div class="col-md-3"><label class="form-label">Du</label>
            <input type="date" class="form-control" [value]="leaveFrom()" (input)="leaveFrom.set($any($event.target).value)" /></div>
          <div class="col-md-3"><label class="form-label">Au (optionnel)</label>
            <input type="date" class="form-control" [value]="leaveUntil()" (input)="leaveUntil.set($any($event.target).value)" /></div>
          <div class="col-md-3"><button cButton color="warning" (click)="declareLeave(s)">Déclarer</button></div>
        </div>
      </c-card-body>
    </c-card>
  }

  <!-- ===== S3 : recommandation ===== -->
  <c-card class="mb-4">
    <c-card-header>
      <strong>Quel technicien envoyer ?</strong>
      <div class="small text-body-secondary">User + Bâtiments (GraphQL) + Fuites + Maintenance</div>
    </c-card-header>
    <c-card-body>
      <div class="row g-2 align-items-end mb-3">
        <div class="col-md-3"><label class="form-label">Bâtiment (ID)</label>
          <input type="number" min="1" class="form-control" [value]="recoBuilding() ?? ''" (input)="recoBuilding.set($any($event.target).value ? +$any($event.target).value : null)" /></div>
        <div class="col-md-3"><label class="form-label">Spécialité (optionnel)</label>
          <input class="form-control" [value]="recoSpeciality()" (input)="recoSpeciality.set($any($event.target).value)" /></div>
        <div class="col-md-3"><button cButton color="primary" (click)="recommend()">Rechercher</button></div>
      </div>
      @if (recoError()) { <div class="alert alert-danger">{{ recoError() }}</div> }
      @if (reco(); as r) {
        <p>{{ r.buildingName }} ({{ r.city }}) — urgence <c-badge [color]="urgencyColor(r.urgency)">{{ r.urgency }}</c-badge>,
          {{ r.activeLeaks }} fuite(s) ouverte(s), risque max {{ r.highestLeakRisk }}, perte {{ r.estimatedLossM3Day | number:'1.0-2' }} m³/j</p>
        @if (r.degradedServices.length) { <p class="small text-warning">Mode dégradé : {{ r.degradedServices.join(', ') }}</p> }
        <table cTable small>
          <thead><tr><th>#</th><th>Technicien</th><th>Score</th><th>Raisons</th></tr></thead>
          <tbody>
            @for (c of r.candidates; track c.technicianId; let i = $index) {
              <tr><td>{{ i + 1 }}</td><td>{{ c.fullName }} <span class="small text-body-secondary">({{ c.speciality }}, {{ c.serviceZone }})</span></td>
                <td><strong>{{ c.score }}</strong></td><td class="small">{{ c.reasons.join(' · ') }}</td></tr>
            } @empty { <tr><td colspan="4" class="text-body-secondary">Aucun technicien disponible</td></tr> }
          </tbody>
        </table>
      }
    </c-card-body>
  </c-card>
  `
})
export class UtilisateursComponent implements OnInit {
  private service = inject(UserService);

  users = signal<User[]>([]);
  loading = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');
  formError = signal('');

  role = signal<RoleFilter>('ALL');
  status = signal<StatusFilter>('ALL');
  roles: RoleFilter[] = ['ALL', 'ADMIN', 'MANAGER', 'TECHNICIAN', 'CONSUMER'];
  statuses: StatusFilter[] = ['ALL', 'ACTIVE', 'INACTIVE', 'LOCKED'];

  roleOptions: RoleName[] = ['CONSUMER', 'MANAGER', 'TECHNICIAN', 'ADMIN'];
  firstName = signal(''); lastName = signal(''); email = signal(''); password = signal('');
  formRole = signal<RoleName>('CONSUMER'); speciality = signal(''); zone = signal('');

  selected = signal<User | null>(null);
  workload = signal<Workload | null>(null);
  report = signal<PerformanceReport | null>(null);
  detailError = signal('');
  leaveFrom = signal(new Date().toISOString().substring(0, 10));
  leaveUntil = signal('');

  recoBuilding = signal<number | null>(null);
  recoSpeciality = signal('');
  reco = signal<Recommendation | null>(null);
  recoError = signal('');

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.list(this.role(), this.status()).subscribe({
      next: page => { this.users.set(page.content); this.loading.set(false); },
      error: err => { this.error.set(this.describe(err)); this.loading.set(false); }
    });
  }

  create(): void {
    this.formError.set(''); this.message.set('');
    if (!this.firstName() || !this.lastName() || !this.email() || this.password().length < 8) {
      this.formError.set('Prénom, nom, e-mail et mot de passe (8 caractères min.) sont obligatoires.');
      return;
    }
    this.saving.set(true);
    this.service.create({
      firstName: this.firstName(), lastName: this.lastName(), email: this.email(), password: this.password(),
      role: this.formRole(),
      speciality: this.formRole() === 'TECHNICIAN' ? this.speciality() : undefined,
      serviceZone: this.formRole() === 'TECHNICIAN' ? this.zone() : undefined
    }).subscribe({
      next: () => {
        this.saving.set(false);
        this.message.set('Utilisateur créé');
        this.firstName.set(''); this.lastName.set(''); this.email.set(''); this.password.set('');
        this.load();
      },
      error: err => { this.saving.set(false); this.formError.set(this.describe(err)); }
    });
  }

  deactivate(u: User): void {
    this.message.set(''); this.error.set('');
    this.service.deactivateSafely(u.id).subscribe({
      next: res => { this.message.set(res.message); this.load(); },
      error: err => this.error.set(this.describe(err))
    });
  }

  reactivate(u: User): void {
    this.service.reactivate(u.id).subscribe({
      next: () => {
        if (u.role === 'TECHNICIAN') this.service.setAvailability(u.id, 'AVAILABLE').subscribe({ complete: () => this.load() });
        else this.load();
        this.message.set('Compte réactivé');
      },
      error: err => this.error.set(this.describe(err))
    });
  }

  openTechnician(u: User): void {
    this.selected.set(u);
    this.workload.set(null); this.report.set(null); this.detailError.set('');
    this.service.workload(u.id).subscribe({ next: w => this.workload.set(w), error: err => this.detailError.set(this.describe(err)) });
    this.service.performance(u.id).subscribe({ next: r => this.report.set(r), error: err => this.detailError.set(this.describe(err)) });
  }

  declareLeave(u: User): void {
    this.service.declareLeave(u.id, this.leaveFrom(), this.leaveUntil()).subscribe({
      next: () => { this.message.set('Congé enregistré : le service Maintenance va réaffecter les interventions.'); this.load(); },
      error: err => this.error.set(this.describe(err))
    });
  }

  recommend(): void {
    this.reco.set(null); this.recoError.set('');
    const id = this.recoBuilding();
    if (!id || id < 1) { this.recoError.set('Indiquez un identifiant de bâtiment.'); return; }
    this.service.recommend(id, this.recoSpeciality()).subscribe({
      next: r => this.reco.set(r),
      error: err => this.recoError.set(this.describe(err))
    });
  }

  private describe(err: { status?: number; error?: { message?: string } }): string {
    if (!err.status) return 'Gateway injoignable';
    return (err.error?.message ?? 'Erreur') + ' (' + err.status + ')';
  }

  statusColor(s: UserStatus): string {
    return ({ ACTIVE: 'success', INACTIVE: 'secondary', LOCKED: 'danger' } as Record<string, string>)[s] ?? 'secondary';
  }
  availabilityColor(a: Availability): string {
    return ({ AVAILABLE: 'success', BUSY: 'warning', UNAVAILABLE: 'secondary' } as Record<string, string>)[a] ?? 'secondary';
  }
  levelColor(l: string): string {
    return ({ FREE: 'success', NORMAL: 'info', HIGH: 'warning', OVERLOADED: 'danger' } as Record<string, string>)[l] ?? 'secondary';
  }
  urgencyColor(u: string): string {
    return ({ IMMEDIATE: 'danger', WITHIN_24H: 'warning', WITHIN_72H: 'info', PLANNED: 'success' } as Record<string, string>)[u] ?? 'secondary';
  }
}
