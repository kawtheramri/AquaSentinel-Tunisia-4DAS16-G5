import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { TableModule, ButtonModule, FormModule, BadgeModule } from '@coreui/angular';
import { EMPTY, catchError, switchMap } from 'rxjs';
import { BuildingService, errorMessage } from './building.service';
import { Building, isShared } from './batiment.model';

@Component({
  selector: 'app-batiments-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, TableModule, ButtonModule, FormModule, BadgeModule],
  template: `
    <div class="my-3 p-3 border">
      <h5>Nouveau bâtiment</h5>
      <form [formGroup]="form" (ngSubmit)="create()" class="row g-3">
        <div class="col-md-4"><input formControlName="code" placeholder="Code" class="form-control"></div>
        <div class="col-md-4"><input formControlName="name" placeholder="Nom" class="form-control"></div>
        <div class="col-md-4">
          <select formControlName="type" class="form-select">
            <option *ngFor="let t of types" [value]="t">{{t}}</option>
          </select>
        </div>
        <div class="col-12"><button type="submit" [disabled]="form.invalid" class="btn btn-primary">Créer</button></div>
      </form>
    </div>

    <div *ngIf="error()" class="alert alert-danger">{{error()}}</div>

    <table cTable hover>
      <thead><tr><th>Code</th><th>Nom</th><th>Statut</th><th>Actions</th></tr></thead>
      <tbody>
        <tr *ngFor="let b of buildings()" (click)="service.select(b)"
            [class.table-active]="service.selectedBuilding()?.id === b.id" style="cursor: pointer">
          <td>{{b.code}}</td><td>{{b.name}}</td>
          <td><c-badge [color]="b.status === 'ACTIVE' ? 'success' : b.status === 'INACTIVE' ? 'secondary' : 'warning'">{{b.status}}</c-badge></td>
          <td>
            <button cButton color="danger" size="sm" (click)="$event.stopPropagation(); delete(b.id)" [disabled]="isShared(b)">Supprimer</button>
          </td>
        </tr>
        <tr *ngIf="!buildings().length"><td colspan="4">Aucun bâtiment à afficher.</td></tr>
      </tbody>
    </table>
  `
})
export class BatimentsListComponent {
  readonly service = inject(BuildingService);
  readonly isShared = isShared;
  readonly types = ['HOUSE', 'APARTMENT_BUILDING', 'HOTEL', 'OFFICE', 'FACTORY', 'PUBLIC_BUILDING'];
  readonly buildings = signal<Building[]>([]);
  readonly error = signal('');

  readonly form = inject(FormBuilder).nonNullable.group({
    code: ['', Validators.required],
    name: ['', Validators.required],
    type: ['HOUSE', Validators.required]
  });

  constructor() {
    toObservable(this.service.changes).pipe(
      switchMap(() => this.service.query('{ buildings { id code name type status } }').pipe(
        catchError(e => { this.error.set(errorMessage(e)); return EMPTY; })
      )),
      takeUntilDestroyed()
    ).subscribe(d => this.buildings.set(d.buildings));
  }

  create() {
    this.error.set('');
    this.service.query('mutation($in: BuildingCreateInput!) { createBuilding(input: $in) { id } }', { in: this.form.getRawValue() })
      .subscribe({
        next: () => { this.form.reset(); this.service.notifyChanged(); },
        error: e => this.error.set(errorMessage(e))
      });
  }

  delete(id: string) {
    this.error.set('');
    this.service.query('mutation($id: ID!) { deleteBuilding(id: $id) }', { id }).subscribe({
      next: () => {
        if (this.service.selectedBuilding()?.id === id) this.service.select(null);
        this.service.notifyChanged();
      },
      error: e => this.error.set(errorMessage(e))
    });
  }
}
