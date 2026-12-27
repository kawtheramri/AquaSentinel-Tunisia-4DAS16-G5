import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { ButtonModule, TableModule } from '@coreui/angular';
import { EMPTY, Subject, catchError, combineLatest, startWith, switchMap } from 'rxjs';
import { BuildingService, errorMessage } from './building.service';

interface Meter { meterRef: string; status: string; installedAt: string; }

@Component({
  selector: 'app-batiments-meters',
  standalone: true,
  imports: [CommonModule, FormsModule, ButtonModule, TableModule],
  template: `
    <div *ngIf="building() as b; else noBuilding" class="p-3">
      <h5>Compteurs : {{b.name}}</h5>
      <div *ngIf="error()" class="alert alert-danger">{{error()}}</div>
      <table cTable hover>
        <thead><tr><th>Ref</th><th>Status</th><th>Installé le</th></tr></thead>
        <tbody>
          <tr *ngFor="let m of meters()"><td>{{m.meterRef}}</td><td>{{m.status}}</td><td>{{m.installedAt}}</td></tr>
        </tbody>
      </table>
      <div class="mt-3 border p-2 d-flex flex-wrap gap-2">
        <input [(ngModel)]="newMeter.meterRef" placeholder="Ref" class="form-control w-auto">
        <input [(ngModel)]="newMeter.initialIndexM3" type="number" placeholder="Index" class="form-control w-auto">
        <button cButton (click)="install()" [disabled]="!newMeter.meterRef">Installer</button>
      </div>
    </div>
    <ng-template #noBuilding><div class="p-3">Sélectionnez un bâtiment.</div></ng-template>
  `
})
export class BatimentsMetersComponent {
  private service = inject(BuildingService);
  private reload$ = new Subject<void>();
  readonly building = this.service.selectedBuilding;
  readonly meters = signal<Meter[]>([]);
  readonly error = signal('');
  newMeter = { meterRef: '', initialIndexM3: 0 };

  constructor() {
    combineLatest([toObservable(this.building), this.reload$.pipe(startWith(undefined))]).pipe(
      switchMap(([b]) => {
        this.meters.set([]);
        this.error.set('');
        if (!b) return EMPTY;
        return this.service.query(
          'query($id: ID!) { metersByBuilding(buildingId: $id) { meterRef status installedAt } }', { id: b.id }
        ).pipe(catchError(e => { this.error.set(errorMessage(e)); return EMPTY; }));
      }),
      takeUntilDestroyed()
    ).subscribe(d => this.meters.set(d.metersByBuilding ?? []));
  }

  install() {
    const b = this.building();
    if (!b) return;
    this.error.set('');
    this.service.query('mutation($in: MeterCreateInput!) { installMeter(input: $in) { id } }', {
      in: { ...this.newMeter, buildingId: b.id }
    }).subscribe({
      next: () => { this.newMeter = { meterRef: '', initialIndexM3: 0 }; this.reload$.next(); },
      error: e => this.error.set(errorMessage(e))
    });
  }
}
