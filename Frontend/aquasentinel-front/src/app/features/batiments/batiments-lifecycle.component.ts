import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ButtonModule } from '@coreui/angular';
import { BuildingService, errorMessage } from './building.service';
import { isShared } from './batiment.model';

const MUTATIONS = {
  activate: 'activateBuilding',
  deactivate: 'deactivateBuilding',
  safeDeactivate: 'deactivateBuildingSafely'
} as const;

@Component({
  selector: 'app-batiments-lifecycle',
  standalone: true,
  imports: [CommonModule, ButtonModule],
  template: `
    <div *ngIf="building() as b; else noBuilding" class="p-3">
      <h5>Bâtiment : {{b.name}} ({{b.status}})</h5>
      <div class="mb-3 d-flex flex-wrap gap-2">
        <button cButton color="primary" disabled>Affecter responsable</button>
        <button cButton color="success" [disabled]="b.status !== 'INACTIVE'" (click)="action('activate')">Activer</button>
        <button cButton color="secondary" [disabled]="b.status !== 'ACTIVE'" (click)="action('deactivate')">Désactiver</button>
        <button cButton color="warning" [disabled]="b.status !== 'ACTIVE' || isShared(b)" (click)="action('safeDeactivate')">Désactiver en sécurité</button>
      </div>
      <p><small>La désactivation en sécurité vérifie l'absence d'interventions ouvertes.
        L'affectation d'un responsable n'est pas encore implémentée.</small></p>
      <div *ngIf="result() as r">
        <div *ngIf="r.id === b.id" class="alert mt-3" [class.alert-success]="!r.isError" [class.alert-danger]="r.isError">{{r.text}}</div>
      </div>
    </div>
    <ng-template #noBuilding><div class="p-3">Sélectionnez un bâtiment.</div></ng-template>
  `
})
export class BatimentsLifecycleComponent {
  private service = inject(BuildingService);
  readonly building = this.service.selectedBuilding;
  readonly isShared = isShared;
  readonly result = signal<{ id: string; text: string; isError: boolean } | null>(null);

  action(type: keyof typeof MUTATIONS) {
    const b = this.building();
    if (!b) return;
    const name = MUTATIONS[type];
    this.result.set(null);
    this.service.query(`mutation($id: ID!) { ${name}(id: $id) { id status } }`, { id: b.id }).subscribe({
      next: d => {
        // Ne pas écraser la sélection si l'utilisateur a changé de bâtiment entre-temps.
        if (this.building()?.id === b.id) this.service.select({ ...b, status: d[name].status });
        this.service.notifyChanged();
        this.result.set({ id: b.id, text: 'Succès', isError: false });
      },
      error: e => this.result.set({ id: b.id, text: errorMessage(e), isError: true })
    });
  }
}
