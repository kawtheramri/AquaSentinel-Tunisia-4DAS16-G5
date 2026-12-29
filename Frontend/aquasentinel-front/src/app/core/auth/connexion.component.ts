import { Component, inject, input } from '@angular/core';
import { ButtonDirective, CardBodyComponent, CardComponent } from '@coreui/angular';
import { KeycloakAuthService } from './keycloak-auth.service';

@Component({
  selector: 'app-connexion',
  imports: [CardComponent, CardBodyComponent, ButtonDirective],
  template: `
  <div class="min-vh-100 d-flex align-items-center justify-content-center bg-body-tertiary p-3">
    <c-card style="max-width: 26rem" class="w-100">
      <c-card-body class="text-center p-4">
        <h1 class="h3">💧 AquaSentinel</h1>
        <p class="text-body-secondary">Session expirée ou connexion échouée. Reconnectez-vous pour continuer.</p>
        <button cButton type="button" color="primary" class="w-100" (click)="auth.login(retour())">Se connecter</button>
      </c-card-body>
    </c-card>
  </div>
  `
})
export class ConnexionComponent {
  readonly auth = inject(KeycloakAuthService);
  readonly retour = input<string>(); // page demandée avant la connexion (?retour=)
}
