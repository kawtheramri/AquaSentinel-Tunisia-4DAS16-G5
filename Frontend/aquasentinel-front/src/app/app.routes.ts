import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';

// mêmes rôles que la Gateway (SecurityConfig)
export const ROLES = {
  utilisateurs: ['ADMIN'],
  interventions: ['ADMIN', 'TECHNICIEN'],
  pieces: ['ADMIN', 'TECHNICIEN'],
  facturation: ['ADMIN', 'AGENT_FACTURATION']
};

export const routes: Routes = [
  {
    path: 'connexion',
    loadComponent: () => import('./core/auth/connexion.component').then(m => m.ConnexionComponent),
    data: { title: 'Connexion' }
  },
  {
    path: '',
    redirectTo: 'dashboard',
    pathMatch: 'full'
  },
  {
    path: '',
    loadComponent: () => import('./layout').then(m => m.DefaultLayoutComponent),
    data: {
      title: 'Home'
    },
    canActivateChild: [authGuard],
    children: [
      {
        path: 'acces-refuse',
        loadComponent: () => import('./core/auth/acces-refuse.component').then(m => m.AccesRefuseComponent),
        data: { title: 'Accès refusé' }
      },
      {
        path: 'dashboard',
        loadComponent: () => import('./features/accueil/accueil.component').then(m => m.AccueilComponent),
        data: { title: 'Tableau de bord' }
      },
      {
        path: 'utilisateurs',
        loadComponent: () => import('./features/utilisateurs/utilisateurs.component').then(m => m.UtilisateursComponent),
        data: { title: 'Utilisateurs', roles: ROLES.utilisateurs }
      },
      {
        path: 'consommation',
        loadComponent: () => import('./features/consommation/consommation.component').then(m => m.ConsommationComponent),
        data: { title: 'Consommation' }
      },
      {
        path: 'fuites',
        loadComponent: () => import('./features/fuites/fuites.component').then(m => m.FuitesComponent),
        data: { title: 'Fuites' }
      },
      {
        path: 'interventions',
        loadComponent: () => import('./features/interventions/interventions.component').then(m => m.InterventionsComponent),
        data: { title: 'Interventions', roles: ROLES.interventions }
      },
      {
        path: 'batiments',
        loadChildren: () => import('./features/batiments/routes').then((m) => m.routes)
      },
      { path: 'facturation', loadComponent: () => import('./features/facturation/facturation.component').then(m => m.FacturationComponent), data: { title: 'Facturation', roles: ROLES.facturation } },
      {
        path: 'pieces',
        loadComponent: () => import('./features/pieces/pieces.component').then(m => m.PiecesComponent),
        data: { title: 'Pièces de rechange', roles: ROLES.pieces }
      },
      {
        path: 'components',
        loadChildren: () => import('./views/components/routes').then((m) => m.routes)
      },
      {
        path: 'forms',
        loadChildren: () => import('./views/forms/routes').then((m) => m.routes)
      },
      {
        path: 'icons',
        loadChildren: () => import('./views/icons/routes').then((m) => m.routes)
      },
      {
        path: 'widgets',
        loadChildren: () => import('./views/widgets/routes').then((m) => m.routes)
      },
      {
        path: 'charts',
        loadChildren: () => import('./views/charts/routes').then((m) => m.routes)
      }
    ]
  },
  {
    path: 'authentication',
    loadChildren: () => import('./views/authentication/routes').then((m) => m.routes)
  },
  {
    path: 'error-pages',
    loadChildren: () => import('./views/error-pages/routes').then((m) => m.routes)
  },
  { path: '**', redirectTo: 'dashboard' }
];
