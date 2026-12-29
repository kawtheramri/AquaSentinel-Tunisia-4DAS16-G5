import { inject } from '@angular/core';
import { CanActivateChildFn, Router } from '@angular/router';
import { KeycloakAuthService } from './keycloak-auth.service';

/**
 * Bloque les pages sans connexion Keycloak.
 * Si la route a une liste `data.roles`, il faut au moins un de ces rôles (mêmes règles que la Gateway).
 */
export const authGuard: CanActivateChildFn = async (route, state) => {
  const auth = inject(KeycloakAuthService);
  const router = inject(Router);
  await auth.init(); // attend l'échange du code Keycloak

  if (!auth.authenticated()) {
    return router.createUrlTree(['/connexion'], { queryParams: { retour: state.url } });
  }
  return auth.hasAnyRole(route.data['roles']) || router.createUrlTree(['/acces-refuse']);
};
