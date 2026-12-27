export interface Building {
  id: string;
  code: string;
  name: string;
  type: string;
  status: 'ACTIVE' | 'INACTIVE' | 'TO_ASSIGN';
  address?: string;
  city?: string;
  surfaceM2?: number;
  occupantsCount?: number;
  tariffCategory?: string;
}

export interface BuildingCreateInput {
  code: string;
  name: string;
  type: string;
  address?: string;
  city?: string;
  surfaceM2?: number;
  occupantsCount?: number;
  tariffCategory?: string;
}

/** Bâtiment protégé : ni suppression ni désactivation en sécurité. */
export function isShared(b: Building): boolean {
  return b.id === '1' && !b.code.startsWith('SEED-');
}
