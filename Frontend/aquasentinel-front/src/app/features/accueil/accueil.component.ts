import { Component, computed, inject, OnInit, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  ColComponent, RowComponent
} from '@coreui/angular';
import { IconComponent } from '@coreui/icons-angular';
import { KeycloakAuthService } from '../../core/auth/keycloak-auth.service';
import { LeakService } from '../fuites/leak.service';
import { Leak } from '../fuites/leak.model';

interface MsCard {
  key: string;      // nom Eureka en MAJUSCULES
  label: string;
  owner: string;
  icon: string;
  route: string;
  db: string;
}

@Component({
  selector: 'app-accueil',
  standalone: true,
  imports: [DecimalPipe, RouterLink, RowComponent, ColComponent, CardComponent,
            CardBodyComponent, BadgeComponent, ButtonDirective, IconComponent],
  template: `
  <div class="d-flex flex-wrap justify-content-between align-items-start gap-3 mb-4">
    <div>
      <h3 class="mb-1">💧 Tableau de bord AquaSentinel</h3>
      <div class="text-body-secondary">Suivi de la consommation d'eau et détection des fuites</div>
    </div>
    @if (auth.isAdmin()) {
      <div class="d-flex gap-2 align-items-center">
        <c-badge [color]="gatewayUp() ? 'success' : 'danger'" class="p-2">
          {{ gatewayUp() ? 'Gateway connectée' : 'Gateway injoignable' }}
        </c-badge>
        <c-badge color="info" class="p-2">{{ upCount() }}/{{ services.length }} services actifs</c-badge>
        <button cButton size="sm" color="secondary" variant="outline" (click)="refresh()">↻</button>
      </div>
    }
  </div>

  <c-row class="g-4 mb-4">
    <c-col sm="6" xl="3">
      <c-card class="text-white bg-primary h-100" [routerLink]="'/batiments'" style="cursor: pointer">
        <c-card-body>
          <div class="fs-2 fw-bold">{{ buildingCount() }}</div><div>Bâtiments suivis</div>
        </c-card-body>
      </c-card>
    </c-col>
    <c-col sm="6" xl="3">
      <c-card class="text-white bg-info h-100" [routerLink]="'/consommation'" style="cursor: pointer">
        <c-card-body>
          <div class="fs-2 fw-bold">{{ measurementCount() }}</div><div>Relevés de consommation</div>
        </c-card-body>
      </c-card>
    </c-col>
    <c-col sm="6" xl="3">
      <c-card class="text-white bg-danger h-100" [routerLink]="'/fuites'" style="cursor: pointer">
        <c-card-body>
          <div class="fs-2 fw-bold">{{ criticalLeaks() }}</div><div>Fuites critiques ouvertes</div>
        </c-card-body>
      </c-card>
    </c-col>
    <c-col sm="6" xl="3">
      <c-card class="text-white bg-warning h-100" [routerLink]="'/fuites'" style="cursor: pointer">
        <c-card-body>
          <div class="fs-2 fw-bold">{{ lossPerDay() | number:'1.0-1' }} m³</div><div>Perte d'eau estimée / jour</div>
        </c-card-body>
      </c-card>
    </c-col>
  </c-row>

  <h5 class="mb-3">Accès rapide</h5>
  <c-row class="g-4 mb-4">
    <c-col md="6" xl="4">
      <c-card class="h-100">
        <c-card-body>
          <div class="d-flex align-items-center gap-2 mb-2">
            <c-icon name="cilBuilding" size="xl" class="text-primary"></c-icon>
            <div class="fw-semibold">Bâtiments</div>
          </div>
          <div class="small text-body-secondary mb-3">Ajoutez un bâtiment, consultez ses compteurs et gérez son cycle de vie.</div>
          <a cButton size="sm" color="primary" [routerLink]="'/batiments'">Ajouter un bâtiment</a>
        </c-card-body>
      </c-card>
    </c-col>
    <c-col md="6" xl="4">
      <c-card class="h-100">
        <c-card-body>
          <div class="d-flex align-items-center gap-2 mb-2">
            <c-icon name="cilWarning" size="xl" class="text-danger"></c-icon>
            <div class="fw-semibold">Fuites</div>
          </div>
          <div class="small text-body-secondary mb-3">Consultez les fuites détectées, leur niveau de risque et les pertes estimées.</div>
          <a cButton size="sm" color="primary" variant="outline" [routerLink]="'/fuites'">Voir les fuites</a>
        </c-card-body>
      </c-card>
    </c-col>
    <c-col md="6" xl="4">
      <c-card class="h-100">
        <c-card-body>
          <div class="d-flex align-items-center gap-2 mb-2">
            <c-icon name="cilDrop" size="xl" class="text-info"></c-icon>
            <div class="fw-semibold">Consommation</div>
          </div>
          <div class="small text-body-secondary mb-3">Relevés, bilans et suivi de la consommation d'eau par bâtiment.</div>
          <a cButton size="sm" color="primary" variant="outline" [routerLink]="'/consommation'">Voir la consommation</a>
        </c-card-body>
      </c-card>
    </c-col>
  </c-row>

  @if (auth.isAdmin()) {
    <h5 class="mb-3">Supervision technique <c-badge color="secondary">ADMIN</c-badge></h5>
    <c-row class="g-4 mb-4">
      <c-col sm="6" xl="3">
        <c-card class="text-white bg-secondary h-100"><c-card-body>
          <div class="fs-2 fw-bold">{{ upCount() }}/{{ services.length }}</div><div>Microservices en ligne</div>
        </c-card-body></c-card>
      </c-col>
      <c-col sm="6" xl="3">
        <c-card class="text-white bg-dark h-100"><c-card-body>
          <div class="fs-2 fw-bold">{{ totalInstances() }}</div><div>Instances enregistrées (Eureka)</div>
        </c-card-body></c-card>
      </c-col>
    </c-row>

    <c-row class="g-4 mb-4">
      @for (ms of services; track ms.key) {
        <c-col md="6" xl="4" xxl="3">
          <c-card class="h-100">
            <c-card-body>
              <div class="d-flex justify-content-between align-items-start mb-2">
                <div class="d-flex align-items-center gap-2">
                  <c-icon [name]="ms.icon" size="xl" class="text-primary"></c-icon>
                  <div>
                    <div class="fw-semibold">{{ ms.label }}</div>
                    <div class="small text-body-secondary">{{ ms.owner }}</div>
                  </div>
                </div>
                <c-badge [color]="instances(ms.key) > 0 ? 'success' : 'danger'">
                  {{ instances(ms.key) > 0 ? 'UP' : 'DOWN' }}
                </c-badge>
              </div>
              <div class="small text-body-secondary mb-3">
                {{ instances(ms.key) }} instance(s) · base {{ ms.db }}
              </div>
              <a cButton size="sm" color="primary" variant="outline" [routerLink]="ms.route">Ouvrir</a>
            </c-card-body>
          </c-card>
        </c-col>
      }
    </c-row>
  }
  `
})
export class AccueilComponent implements OnInit {
  private http = inject(HttpClient);
  private leakService = inject(LeakService);
  readonly auth = inject(KeycloakAuthService);

  services: MsCard[] = [
    { key: 'SERVICE-UTILISATEURS',     label: 'Utilisateurs',        owner: 'Manar Fares',          icon: 'cilPeople',      route: '/utilisateurs',  db: 'MySQL' },
    { key: 'SERVICE-BATIMENTS',        label: 'Bâtiments (GraphQL)', owner: 'Équipe',               icon: 'cilBuilding',    route: '/batiments',     db: 'MySQL' },
    { key: 'SERVICE-CONSOMMATION',     label: 'Consommation',        owner: 'Yasmine Maatougui',    icon: 'cilDrop',        route: '/consommation',  db: 'PostgreSQL' },
    { key: 'SERVICE-DETECTION-FUITES', label: 'Détection de fuites', owner: 'Kawther Amri',         icon: 'cilWarning',     route: '/fuites',        db: 'MongoDB' },
    { key: 'SERVICE-INTERVENTIONS',    label: 'Interventions',       owner: 'Loussaif Amine Bhiri', icon: 'cilTask',        route: '/interventions', db: 'MySQL' },
    { key: 'SERVICE-PIECES-RECHANGE',  label: 'Pièces de rechange',  owner: 'Balkiss Youssfi',      icon: 'cilSettings',    route: '/pieces',        db: 'MySQL' },
    { key: 'SERVICE-FACTURATION',      label: 'Facturation',         owner: 'Khairi Charrad',       icon: 'cilDescription', route: '/facturation',   db: 'MySQL' }
  ];

  apps = signal<Record<string, number>>({});
  gatewayUp = signal(false);
  leaks = signal<Leak[]>([]);
  buildingCount = signal(0);
  measurementCount = signal(0);

  upCount = computed(() => this.services.filter(s => (this.apps()[s.key] ?? 0) > 0).length);
  totalInstances = computed(() => this.services.reduce((n, s) => n + (this.apps()[s.key] ?? 0), 0));
  openLeaks = computed(() => this.leaks().filter(l => l.status === 'NEW' || l.status === 'VERIFIED'));
  criticalLeaks = computed(() => this.openLeaks().filter(l => l.riskLevel === 'CRITICAL').length);
  lossPerDay = computed(() => this.openLeaks().reduce((s, l) => s + (l.estimatedLossM3Day ?? 0), 0));

  ngOnInit(): void { this.refresh(); }

  instances(key: string): number { return this.apps()[key] ?? 0; }

  refresh(): void {
    if (this.auth.isAdmin()) {
      // Etat de tous les services : health de la Gateway (liste Eureka)
      this.http.get<any>('/actuator/health').subscribe({
        next: h => {
          const a = h?.components?.discoveryComposite?.components?.eureka?.details?.applications ?? {};
          this.apps.set(a);
          this.gatewayUp.set(h?.status === 'UP');
        },
        error: () => { this.apps.set({}); this.gatewayUp.set(false); }
      });
    }
    // Chiffres métier
    this.leakService.getAll().subscribe({
      next: d => this.leaks.set(Array.isArray(d) ? d : []),
      error: () => this.leaks.set([])
    });
    this.http.post<any>('/graphql', { query: '{ buildings { id } }' }).subscribe({
      next: d => this.buildingCount.set(d?.data?.buildings?.length ?? 0),
      error: () => this.buildingCount.set(0)
    });
    this.http.get<any[]>('/api/measurements').subscribe({
      next: d => this.measurementCount.set(Array.isArray(d) ? d.length : 0),
      error: () => this.measurementCount.set(0)
    });
  }
}
