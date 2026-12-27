import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { Building } from './batiment.model';

@Injectable({ providedIn: 'root' })
export class BuildingService {
  private http = inject(HttpClient);
  private url = '/graphql';

  private readonly selected = signal<Building | null>(null);
  private readonly version = signal(0);

  /** Bâtiment sélectionné, partagé entre les onglets. */
  readonly selectedBuilding = this.selected.asReadonly();
  /** Incrémenté à chaque modification pour recharger la liste. */
  readonly changes = this.version.asReadonly();

  select(b: Building | null) { this.selected.set(b); }
  notifyChanged() { this.version.update(v => v + 1); }

  query(query: string, variables: Record<string, unknown> = {}): Observable<any> {
    return this.http.post<any>(this.url, { query, variables }).pipe(
      map(res => {
        if (res.errors?.length) throw res.errors[0];
        return res.data;
      })
    );
  }
}

export function errorMessage(e: any): string {
  const code = e?.extensions?.code;
  return (e?.message ?? 'Erreur inconnue') + (code ? ` (${code})` : '');
}
