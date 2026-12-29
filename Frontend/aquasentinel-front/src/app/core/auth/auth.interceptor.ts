import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { KeycloakAuthService } from './keycloak-auth.service';

/**
 * Attache le jeton JWT Keycloak (`Authorization: Bearer <token>`)
 * a tous les appels API vers la Gateway (`/api/**` et `/graphql`).
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const isGatewayCall = req.url.startsWith('/api') || req.url.startsWith('/graphql');
  if (!isGatewayCall) {
    return next(req);
  }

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
  );
};
