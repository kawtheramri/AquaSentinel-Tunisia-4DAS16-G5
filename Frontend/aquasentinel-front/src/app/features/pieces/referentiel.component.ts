import { Component, EventEmitter, inject, OnInit, Output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ButtonDirective, CardBodyComponent, CardComponent, CardHeaderComponent, TableDirective
} from '@coreui/angular';
import { describeError, PieceService } from './piece.service';
import { PartCategory, PartCategoryInput, Supplier, SupplierInput } from './piece.model';

@Component({
  selector: 'app-pieces-referentiel',
  standalone: true,
  imports: [FormsModule, CardComponent, CardHeaderComponent, CardBodyComponent, TableDirective, ButtonDirective],
  template: `
  <c-card class="mb-4">
    <c-card-header class="d-flex justify-content-between align-items-center">
      <div>
        <strong>Catégories</strong>
        <div class="small text-body-secondary">GET/POST/PUT/DELETE /api/categories via la Gateway</div>
      </div>
      <button cButton size="sm" color="info" (click)="load()">↻</button>
    </c-card-header>
    <c-card-body>
      @if (error()) { <div class="alert alert-danger">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-info">{{ message() }}</div> }

      <form class="row g-3 align-items-end mb-4" (ngSubmit)="saveCategory()">
        <div class="col-md-3"><label class="form-label" for="c-name">Nom</label>
          <input id="c-name" name="name" class="form-control" [(ngModel)]="categoryName" /></div>
        <div class="col-md-6"><label class="form-label" for="c-desc">Description</label>
          <input id="c-desc" name="description" class="form-control" [(ngModel)]="categoryDescription" /></div>
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">{{ editCategoryId() ? 'Enregistrer' : 'Créer' }}</button>
          @if (editCategoryId()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="resetCategory()">Annuler</button>
          }
        </div>
      </form>

      <table cTable hover align="middle" responsive>
        <thead><tr><th>ID</th><th>Nom</th><th>Description</th><th class="text-end">Actions</th></tr></thead>
        <tbody>
          @for (c of categories(); track c.id) {
            <tr>
              <td>{{ c.id }}</td><td class="fw-semibold">{{ c.name }}</td><td class="small">{{ c.description ?? '—' }}</td>
              <td class="text-end">
                <button cButton size="sm" color="primary" variant="outline" class="me-1" (click)="editCategory(c)">Modifier</button>
                <button cButton size="sm" color="danger" variant="outline" [disabled]="saving()" (click)="deleteCategory(c)">Supprimer</button>
              </td>
            </tr>
          } @empty { <tr><td colspan="4" class="text-center text-body-secondary py-3">Aucune catégorie</td></tr> }
        </tbody>
      </table>
    </c-card-body>
  </c-card>

  <c-card class="mb-4">
    <c-card-header>
      <strong>Fournisseurs</strong>
      <div class="small text-body-secondary">GET/POST/PUT/DELETE /api/suppliers via la Gateway</div>
    </c-card-header>
    <c-card-body>
      <form class="row g-3 align-items-end mb-4" (ngSubmit)="saveSupplier()">
        <div class="col-md-3"><label class="form-label" for="s-name">Nom</label>
          <input id="s-name" name="name" class="form-control" [(ngModel)]="supplierName" /></div>
        <div class="col-md-2"><label class="form-label" for="s-phone">Téléphone</label>
          <input id="s-phone" name="phone" class="form-control" [(ngModel)]="supplierPhone" /></div>
        <div class="col-md-3"><label class="form-label" for="s-email">Email</label>
          <input id="s-email" name="email" type="email" class="form-control" [(ngModel)]="supplierEmail" /></div>
        <div class="col-md-2"><label class="form-label" for="s-lead">Délai (jours)</label>
          <input id="s-lead" name="leadTimeDays" type="number" min="0" class="form-control" [(ngModel)]="supplierLeadTime" /></div>
        <div class="col-auto d-flex gap-2">
          <button cButton type="submit" color="primary" [disabled]="saving()">{{ editSupplierId() ? 'Enregistrer' : 'Créer' }}</button>
          @if (editSupplierId()) {
            <button cButton type="button" color="secondary" variant="outline" (click)="resetSupplier()">Annuler</button>
          }
        </div>
      </form>

      <table cTable hover align="middle" responsive>
        <thead><tr><th>ID</th><th>Nom</th><th>Téléphone</th><th>Email</th><th class="text-end">Délai (j)</th><th class="text-end">Actions</th></tr></thead>
        <tbody>
          @for (s of suppliers(); track s.id) {
            <tr>
              <td>{{ s.id }}</td><td class="fw-semibold">{{ s.name }}</td>
              <td class="small">{{ s.phone ?? '—' }}</td><td class="small">{{ s.email ?? '—' }}</td>
              <td class="text-end">{{ s.leadTimeDays ?? '—' }}</td>
              <td class="text-end">
                <button cButton size="sm" color="primary" variant="outline" class="me-1" (click)="editSupplier(s)">Modifier</button>
                <button cButton size="sm" color="danger" variant="outline" [disabled]="saving()" (click)="deleteSupplier(s)">Supprimer</button>
              </td>
            </tr>
          } @empty { <tr><td colspan="6" class="text-center text-body-secondary py-3">Aucun fournisseur</td></tr> }
        </tbody>
      </table>
    </c-card-body>
  </c-card>
  `,
  styles: []
})
export class ReferentielComponent implements OnInit {
  @Output() changed = new EventEmitter<void>();
  private service = inject(PieceService);

  categories = signal<PartCategory[]>([]);
  suppliers = signal<Supplier[]>([]);
  saving = signal(false);
  error = signal('');
  message = signal('');

  editCategoryId = signal<number | null>(null);
  categoryName = '';
  categoryDescription = '';

  editSupplierId = signal<number | null>(null);
  supplierName = '';
  supplierPhone = '';
  supplierEmail = '';
  supplierLeadTime = signal<number | null>(null);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.error.set('');
    this.service.getCategories().subscribe({ next: d => this.categories.set(d), error: e => this.error.set(describeError(e)) });
    this.service.getSuppliers().subscribe({ next: d => this.suppliers.set(d), error: e => this.error.set(describeError(e)) });
  }

  // ----- Catégories -----
  editCategory(c: PartCategory): void {
    this.editCategoryId.set(c.id);
    this.categoryName = c.name;
    this.categoryDescription = c.description ?? '';
  }

  resetCategory(): void {
    this.editCategoryId.set(null);
    this.categoryName = '';
    this.categoryDescription = '';
  }

  saveCategory(): void {
    if (!this.categoryName.trim()) { this.error.set('Indiquez un nom de catégorie.'); return; }
    const input: PartCategoryInput = {
      name: this.categoryName.trim(), description: this.categoryDescription.trim() || null
    };
    const id = this.editCategoryId();
    this.saving.set(true);
    (id ? this.service.updateCategory(id, input) : this.service.createCategory(input)).subscribe({
      next: () => { this.saving.set(false); this.resetCategory(); this.message.set('Catégorie enregistrée.'); this.done(); },
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  deleteCategory(c: PartCategory): void {
    this.service.deleteCategory(c.id).subscribe({
      next: () => { this.message.set(`Catégorie ${c.name} supprimée.`); this.done(); },
      error: e => this.error.set(describeError(e))
    });
  }

  // ----- Fournisseurs -----
  editSupplier(s: Supplier): void {
    this.editSupplierId.set(s.id);
    this.supplierName = s.name;
    this.supplierPhone = s.phone ?? '';
    this.supplierEmail = s.email ?? '';
    this.supplierLeadTime.set(s.leadTimeDays);
  }

  resetSupplier(): void {
    this.editSupplierId.set(null);
    this.supplierName = '';
    this.supplierPhone = '';
    this.supplierEmail = '';
    this.supplierLeadTime.set(null);
  }

  saveSupplier(): void {
    if (!this.supplierName.trim()) { this.error.set('Indiquez un nom de fournisseur.'); return; }
    const input: SupplierInput = {
      name: this.supplierName.trim(),
      phone: this.supplierPhone.trim() || null,
      email: this.supplierEmail.trim() || null,
      leadTimeDays: this.supplierLeadTime()
    };
    const id = this.editSupplierId();
    this.saving.set(true);
    (id ? this.service.updateSupplier(id, input) : this.service.createSupplier(input)).subscribe({
      next: () => { this.saving.set(false); this.resetSupplier(); this.message.set('Fournisseur enregistré.'); this.done(); },
      error: e => { this.saving.set(false); this.error.set(describeError(e)); }
    });
  }

  deleteSupplier(s: Supplier): void {
    this.service.deleteSupplier(s.id).subscribe({
      next: () => { this.message.set(`Fournisseur ${s.name} supprimé.`); this.done(); },
      error: e => this.error.set(describeError(e))
    });
  }

  private done(): void {
    this.load();
    this.changed.emit();
  }
}
