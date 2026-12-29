import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { KeycloakAuthService } from './keycloak-auth.service';

/**
 * Attache le jeton JWT Keycloak (`Authorization: Bearer <token>`)
 * a tous les appels API vers la Gateway (`/api/**` et `/graphql`).
 * Si la Gateway repond 401 (jeton expire), on revient a la page de connexion.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const isGatewayCall = req.url.startsWith('/api') || req.url.startsWith('/graphql');
  if (!isGatewayCall) {
    return next(req);
  }

  const router = inject(Router);
  const token = inject(KeycloakAuthService).accessToken();
  if (!token) {
    return next(req);
  }

  return next(
    req.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`,
      },
    }),
  ).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && !router.url.startsWith('/connexion')) {
        void router.navigate(['/connexion'], { queryParams: { retour: router.url } });
      }
      return throwError(() => err);
    }),
  );
};
