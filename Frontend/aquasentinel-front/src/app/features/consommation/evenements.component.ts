import { Component, inject, OnInit, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { concat, toArray } from 'rxjs';
import { describeError } from '../fuites/leak.service';
import { WaterService } from './water.service';
import { SentEvent, WaterEvents } from './water.model';

@Component({
  selector: 'app-conso-evenements',
  standalone: true,
  imports: [DatePipe, DecimalPipe, CardComponent, CardHeaderComponent, CardBodyComponent,
            TableDirective, BadgeComponent, ButtonDirective],
  template: `
  @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }

  <c-card class="mb-4">
    <c-card-header class="d-flex flex-wrap gap-2 justify-content-between align-items-center">
      <div>
        <strong>Événements envoyés</strong>
        <div class="small text-body-secondary">A1 : chaque relevé valide envoie measurement.recorded à Fuites (20 derniers)</div>
      </div>
      <button cButton size="sm" color="info" (click)="load()">↻</button>
    </c-card-header>
    <c-card-body>
      <table cTable hover align="middle" responsive>
        <thead><tr>
          <th>Bâtiment</th><th>Compteur</th><th class="text-end">Consommation (m³)</th>
          <th>Envoyé le</th><th>Statut</th>
        </tr></thead>
        <tbody>
          @for (e of events()?.sent; track e.id) {
            @let data = parse(e);
            <tr>
              <td>#{{ data.buildingId }}</td>
              <td>{{ data.meterRef }}</td>
              <td class="text-end">{{ data.consumptionM3 | number:'1.0-3' }}</td>
              <td>{{ e.sentAt ? (e.sentAt | date:'dd/MM/yyyy HH:mm') : '-' }}</td>
              <td><c-badge [color]="statusColor(e.status)" textColor="white">{{ e.status }}</c-badge></td>
            </tr>
          } @empty {
            <tr><td colspan="5" class="text-center text-body-secondary py-3">{{ loading() ? 'Chargement…' : 'Aucun événement' }}</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Événements reçus</strong>
      <div class="small text-body-secondary">A2 : building.updated crée le bilan de clôture. A3 : leak.resolved enregistre l'eau perdue</div>
    </c-card-header>
    <c-card-body>
      <table cTable hover align="middle" responsive>
        <thead><tr><th>Événement</th><th>Vient de</th><th>Traité le</th></tr></thead>
        <tbody>
          @for (e of events()?.received; track e.eventId) {
            <tr>
              <td class="small">{{ e.eventType }}</td>
              <td>{{ e.eventType === 'leak.resolved' ? 'Fuites (A3)' : 'Bâtiments (A2)' }}</td>
              <td>{{ e.processedAt | date:'dd/MM/yyyy HH:mm' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="3" class="text-center text-body-secondary py-3">{{ loading() ? 'Chargement…' : 'Aucun événement' }}</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Fuites réparées</strong>
      <div class="small text-body-secondary">Enregistrées par A3, utilisées dans la part des fuites (S2)</div>
    </c-card-header>
    <c-card-body>
      <table cTable hover align="middle" responsive>
        <thead><tr>
          <th>Bâtiment</th><th>Début</th><th>Réparée le</th><th class="text-end">Perte (m³/j)</th>
        </tr></thead>
        <tbody>
          @for (l of events()?.repairedLeaks; track l.leakId) {
            <tr>
              <td>#{{ l.buildingId }}</td>
              <td>{{ l.startedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td>{{ l.resolvedAt | date:'dd/MM/yyyy HH:mm' }}</td>
              <td class="text-end fw-semibold">{{ l.lossM3Day | number:'1.0-2' }}</td>
            </tr>
          } @empty {
            <tr><td colspan="4" class="text-center text-body-secondary py-3">{{ loading() ? 'Chargement…' : 'Aucune fuite réparée' }}</td></tr>
          }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Load balancing</strong>
      <div class="small text-body-secondary">6 appels à la suite : la Gateway répartit entre les instances</div>
    </c-card-header>
    <c-card-body>
      <button cButton color="primary" variant="outline" [disabled]="pinging()" (click)="testInstances()">Tester les instances</button>
      @if (answers().length) {
        <ol class="mt-3 mb-0">
          @for (a of answers(); track $index) { <li>{{ a }}</li> }
        </ol>
      }
      @if (pingError()) { <div class="alert alert-warning mt-3 mb-0" role="alert">{{ pingError() }}</div> }
    </c-card-body>
  </c-card>
  `
})
export class EvenementsComponent implements OnInit {
  private service = inject(WaterService);

  events = signal<WaterEvents | null>(null);
  loading = signal(false);
  error = signal('');

  answers = signal<string[]>([]);
  pinging = signal(false);
  pingError = signal('');

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.service.events().subscribe({
      next: e => { this.events.set(e); this.loading.set(false); },
      error: e => { this.error.set(describeError(e)); this.loading.set(false); }
    });
  }

  testInstances(): void {
    this.answers.set([]);
    this.pingError.set('');
    this.pinging.set(true);
    // concat : un appel après l'autre
    concat(...Array.from({ length: 6 }, () => this.service.ping())).pipe(toArray()).subscribe({
      next: a => { this.answers.set(a); this.pinging.set(false); },
      error: e => { this.pingError.set(describeError(e)); this.pinging.set(false); }
    });
  }

  parse(e: SentEvent): { buildingId: number; meterRef: string; consumptionM3: number } {
    return JSON.parse(e.payload);
  }

  statusColor(s: SentEvent['status']): string {
    return { SENT: 'success', PENDING: 'warning', FAILED: 'danger' }[s] ?? 'secondary';
  }
}
