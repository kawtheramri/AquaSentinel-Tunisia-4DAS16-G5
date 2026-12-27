import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ButtonModule } from '@coreui/angular';
import { BuildingService, errorMessage } from './building.service';

@Component({
  selector: 'app-batiments-console',
  standalone: true,
  imports: [CommonModule, FormsModule, ButtonModule],
  template: `
    <div class="p-3">
      <textarea [(ngModel)]="query" class="form-control mb-2" rows="5"></textarea>
      <input [(ngModel)]="vars" class="form-control mb-2" placeholder="JSON variables">
      <button cButton (click)="run()">Exécuter</button>
      <div *ngIf="error()" class="alert alert-danger mt-3">{{error()}}</div>
      <div *ngIf="res()" class="mt-3"><pre>{{res() | json}}</pre></div>
    </div>
  `
})
export class BatimentsConsoleComponent {
  private service = inject(BuildingService);
  query = 'query { buildings { code } }';
  vars = '{}';
  readonly res = signal<unknown>(null);
  readonly error = signal('');

  run() {
    this.res.set(null);
    this.error.set('');
    let variables: Record<string, unknown>;
    try {
      variables = JSON.parse(this.vars || '{}');
    } catch {
      this.error.set('Variables : JSON invalide.');
      return;
    }
    this.service.query(this.query, variables).subscribe({
      next: d => this.res.set(d),
      error: e => this.error.set(errorMessage(e))
    });
  }
}
