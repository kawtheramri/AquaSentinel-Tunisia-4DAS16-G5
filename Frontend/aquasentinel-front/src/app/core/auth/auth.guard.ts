import { inject } from '@angular/core';
import { CanActivateChildFn, Router } from '@angular/router';
import { KeycloakAuthService } from './keycloak-auth.service';

/**
 * Sans connexion, on va directement sur la page de login Keycloak.
 * Si la route a une liste `data.roles`, il faut au moins un de ces rôles (mêmes règles que la Gateway).
 */
export const authGuard: CanActivateChildFn = async (route, state) => {
  const auth = inject(KeycloakAuthService);
  const router = inject(Router);
  await auth.init(); // attend l'échange du code Keycloak

  if (!auth.authenticated()) {
    // si le login vient d'échouer, on s'arrête sur /connexion pour ne pas boucler
    if (auth.loginFailed) {
      return router.createUrlTree(['/connexion'], { queryParams: { retour: state.url } });
    }
    await auth.login(state.url);
    return false;
  }
  return auth.hasAnyRole(route.data['roles']) || router.createUrlTree(['/acces-refuse']);
};
