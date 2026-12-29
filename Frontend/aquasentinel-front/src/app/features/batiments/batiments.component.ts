import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BreadcrumbModule, CardModule } from '@coreui/angular';
import { TabsComponent, TabsListComponent, TabsContentComponent, TabDirective, TabPanelComponent } from '@coreui/angular';
import { KeycloakAuthService } from '../../core/auth/keycloak-auth.service';
import { BatimentsListComponent } from './batiments-list.component';
import { BatimentsLifecycleComponent } from './batiments-lifecycle.component';
import { BatimentsMetersComponent } from './batiments-meters.component';
import { BatimentsFunctionsComponent } from './batiments-functions.component';
import { BatimentsConsoleComponent } from './batiments-console.component';

@Component({
  selector: 'app-batiments',
  standalone: true,
  imports: [
    CommonModule, CardModule, BreadcrumbModule,
    TabsComponent, TabsListComponent, TabsContentComponent, TabDirective, TabPanelComponent,
    BatimentsListComponent, BatimentsLifecycleComponent, BatimentsMetersComponent,
    BatimentsFunctionsComponent, BatimentsConsoleComponent
  ],
  template: `
    <c-breadcrumb>
      <c-breadcrumb-item href="/">Home</c-breadcrumb-item>
      <c-breadcrumb-item active>Bâtiments</c-breadcrumb-item>
    </c-breadcrumb>

    <c-card class="mb-4">
      <c-card-body>
        <h4 class="card-title">Bâtiments</h4>
        <p class="text-medium-emphasis">Ajoutez et gérez les bâtiments suivis, leurs compteurs et leur cycle de vie.</p>

        <c-tabs [(activeItemKey)]="activeTab">
          <c-tabs-list variant="underline-border">
            <button cTab itemKey="batiments">Bâtiments</button>
            <button cTab itemKey="cycle">Cycle de vie</button>
            <button cTab itemKey="compteurs">Compteurs</button>
            @if (auth.isAdmin()) {
              <button cTab itemKey="fonctions">Fonctions à tester</button>
              <button cTab itemKey="console">Console GraphQL</button>
            }
          </c-tabs-list>
          <c-tabs-content>
            <c-tab-panel itemKey="batiments"><app-batiments-list /></c-tab-panel>
            <c-tab-panel itemKey="cycle"><app-batiments-lifecycle /></c-tab-panel>
            <c-tab-panel itemKey="compteurs"><app-batiments-meters /></c-tab-panel>
            @if (auth.isAdmin()) {
              <c-tab-panel itemKey="fonctions"><app-batiments-functions /></c-tab-panel>
              <c-tab-panel itemKey="console"><app-batiments-console /></c-tab-panel>
            }
          </c-tabs-content>
        </c-tabs>
      </c-card-body>
    </c-card>
  `
})
export class BatimentsComponent {
  readonly auth = inject(KeycloakAuthService);
  activeTab = signal('batiments');
}
