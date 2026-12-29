import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ButtonDirective, CardBodyComponent, CardComponent } from '@coreui/angular';
import { KeycloakAuthService } from './keycloak-auth.service';

@Component({
  selector: 'app-acces-refuse',
  imports: [CardComponent, CardBodyComponent, ButtonDirective, RouterLink],
  template: `
  <c-card>
    <c-card-body class="text-center p-5">
      <h1 class="h3">Accès refusé (403)</h1>
      <p class="text-body-secondary">Le compte {{ auth.username() }} n'a pas le rôle nécessaire pour ouvrir cette page.</p>
      <a cButton color="primary" routerLink="/dashboard">Retour au tableau de bord</a>
    </c-card-body>
  </c-card>
  `
})
export class AccesRefuseComponent {
  readonly auth = inject(KeycloakAuthService);
}
