import { Component, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  BadgeComponent, ButtonDirective, CardBodyComponent, CardComponent,
  CardHeaderComponent
} from '@coreui/angular';
import { DemandesComponent } from './demandes.component';
import { PiecesComponent } from './pieces.component';
import { FonctionsComponent } from './fonctions.component';
import { SuiviComponent } from './suivi.component';

type Tab = 'demandes' | 'pieces' | 'fonctions' | 'suivi';

@Component({
  selector: 'app-interventions',
  standalone: true,
  imports: [
    RouterLink,
    CardComponent, CardHeaderComponent, CardBodyComponent,
    DemandesComponent, PiecesComponent, FonctionsComponent, SuiviComponent
  ],
  template: `
  <nav aria-label="Fil d'Ariane">
    <ol class="breadcrumb">
      <li class="breadcrumb-item"><a routerLink="/dashboard">Home</a></li>
      <li class="breadcrumb-item active" aria-current="page">Interventions</li>
    </ol>
  </nav>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Interventions</strong>
      <div class="small text-body-secondary">GET /api/maintenance-requests via la Gateway</div>
    </c-card-header>
  </c-card>

  <ul class="nav nav-tabs mb-4" role="tablist">
    @for (t of tabs; track t.value) {
      <li class="nav-item" role="presentation">
        <button type="button" class="nav-link" role="tab" [id]="'tab-' + t.value"
                [class.active]="tab() === t.value" [attr.aria-selected]="tab() === t.value"
                [attr.aria-controls]="'panel-' + t.value" (click)="tab.set(t.value)">{{ t.label }}</button>
      </li>
    }
  </ul>

  <div id="panel-demandes" role="tabpanel" aria-labelledby="tab-demandes" [hidden]="tab() !== 'demandes'">
    <app-interventions-demandes />
  </div>

  <div id="panel-pieces" role="tabpanel" aria-labelledby="tab-pieces" [hidden]="tab() !== 'pieces'">
    <app-interventions-pieces />
  </div>

  <div id="panel-fonctions" role="tabpanel" aria-labelledby="tab-fonctions" [hidden]="tab() !== 'fonctions'">
    <app-interventions-fonctions />
  </div>

  <div id="panel-suivi" role="tabpanel" aria-labelledby="tab-suivi" [hidden]="tab() !== 'suivi'">
    <app-interventions-suivi />
  </div>
  `,
  styles: []
})
export class InterventionsComponent {
  tabs: { label: string; value: Tab }[] = [
    { label: 'Demandes', value: 'demandes' },
    { label: 'Pièces utilisées', value: 'pieces' },
    { label: 'Fonctions à tester', value: 'fonctions' },
    { label: 'Suivi asynchrone', value: 'suivi' }
  ];
  tab = signal<Tab>('demandes');
}