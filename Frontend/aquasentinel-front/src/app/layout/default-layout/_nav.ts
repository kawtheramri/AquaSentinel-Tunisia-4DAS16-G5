import { INavData } from '@coreui/angular';

export interface AquaNavItem extends INavData {
  /** Rôles autorisés à voir cet élément (tout le monde si absent). */
  roles?: string[];
  /** Éléments réservés à la supervision technique (ADMIN uniquement). */
  adminOnly?: boolean;
}

export const navItems: AquaNavItem[] = [
  {
    name: 'Tableau de bord',
    url: '/dashboard',
    iconComponent: { name: 'cil-speedometer' }
  },
  {
    title: true,
    name: 'Gestion'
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
    iconComponent: { name: 'cil-task' },
    roles: ['ADMIN', 'TECHNICIEN']
  },
  {
    name: 'Facturation',
    url: '/facturation',
    iconComponent: { name: 'cil-description' },
    roles: ['ADMIN', 'AGENT_FACTURATION']
  },
  {
    name: 'Pièces',
    url: '/pieces',
    iconComponent: { name: 'cil-settings' },
    roles: ['ADMIN', 'TECHNICIEN']
  },
  {
    name: 'Utilisateurs',
    url: '/utilisateurs',
    iconComponent: { name: 'cil-people' },
    roles: ['ADMIN']
  },
  {
    title: true,
    name: 'Outils techniques',
    adminOnly: true
  },
  {
    name: 'Test asynchrone',
    url: '/test-async',
    iconComponent: { name: 'cil-bolt' },
    adminOnly: true
  }
];
