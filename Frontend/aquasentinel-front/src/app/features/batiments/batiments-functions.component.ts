import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ButtonModule } from '@coreui/angular';
import { BuildingService, errorMessage } from './building.service';

@Component({
  selector: 'app-batiments-functions',
  standalone: true,
  imports: [CommonModule, ButtonModule],
  template: `
    <div *ngIf="building() as b; else noBuilding" class="p-3">
      <h5>Fonctions pour : {{b.name}}</h5>
      <button cButton (click)="testHealth()">Santé du bâtiment</button>
      <div *ngIf="result() as r">
        <div *ngIf="r.id === b.id" class="mt-3 bg-light p-2"><pre>{{r.data | json}}</pre></div>
      </div>
    </div>
    <ng-template #noBuilding><div class="p-3">Sélectionnez un bâtiment.</div></ng-template>
  `
})
export class BatimentsFunctionsComponent {
  private service = inject(BuildingService);
  readonly building = this.service.selectedBuilding;
  readonly result = signal<{ id: string; data: unknown } | null>(null);

  testHealth() {
    const b = this.building();
    if (!b) return;
    this.result.set(null);
    this.service.query(
      'query($id: ID!) { buildingHealth(id: $id) { buildingName score grade actions { source } } }', { id: b.id }
    ).subscribe({
      next: d => this.result.set({ id: b.id, data: d.buildingHealth }),
      error: e => this.result.set({ id: b.id, data: errorMessage(e) })
    });
  }
}
