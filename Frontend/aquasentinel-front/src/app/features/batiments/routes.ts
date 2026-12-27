import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./batiments.component').then(m => m.BatimentsComponent),
    data: { title: 'Bâtiments' }
  }
];
