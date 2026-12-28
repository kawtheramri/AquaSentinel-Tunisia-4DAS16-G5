import { Routes } from '@angular/router';

export const routes: Routes = [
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
    children: [
      {
        path: 'dashboard',
        loadComponent: () => import('./features/accueil/accueil.component').then(m => m.AccueilComponent),
        data: { title: 'Tableau de bord' }
      },
      {
        path: 'utilisateurs',
        loadComponent: () => import('./features/utilisateurs/utilisateurs.component').then(m => m.UtilisateursComponent),
        data: { title: 'Utilisateurs' }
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
        data: { title: 'Interventions' }
      },
      {
        path: 'batiments',
        loadChildren: () => import('./features/batiments/routes').then((m) => m.routes)
      },
      { path: 'facturation', loadComponent: () => import('./features/facturation/facturation.component').then(m => m.FacturationComponent), data: { title: 'Facturation' } },
      {
        path: 'pieces',
        loadComponent: () => import('./features/pieces/pieces.component').then(m => m.PiecesComponent),
        data: { title: 'Pièces de rechange' }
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
