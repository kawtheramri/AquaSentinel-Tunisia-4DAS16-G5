import { INavData } from '@coreui/angular';

export const navItems: INavData[] = [
  {
    name: 'Tableau de bord',
    url: '/dashboard',
    iconComponent: { name: 'cil-speedometer' }
  },
  {
    title: true,
    name: 'Microservices'
  },
  {
    name: 'Utilisateurs',
    url: '/utilisateurs',
    iconComponent: { name: 'cil-people' }
  },
  {
    name: 'Bâtiments',
    url: '/batiments',
    iconComponent: { name: 'cil-building' }
  },
  {
    name: 'Consommation',
    url: '/consommation',
    iconComponent: { name: 'cil-drop' }
  },
  {
    name: 'Fuites',
    url: '/fuites',
    iconComponent: { name: 'cil-warning' }
  },
  {
    name: 'Interventions',
    url: '/interventions',
    iconComponent: { name: 'cil-task' }
  },
  {
    name: 'Facturation',
    url: '/facturation',
    iconComponent: { name: 'cil-description' }
  },
  {
    name: 'Pièces',
    url: '/pieces',
    iconComponent: { name: 'cil-settings' }
  },
  {
    title: true,
    name: 'Outils'
  },
  {
    name: 'Test asynchrone',
    url: '/test-async',
    iconComponent: { name: 'cil-bolt' }
  }
];
