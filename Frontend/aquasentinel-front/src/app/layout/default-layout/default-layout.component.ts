import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { NgScrollbar } from 'ngx-scrollbar';
import { NgScrollHoverVisibility } from 'ngx-scrollbar/addons';

import {
  ContainerComponent,
  ShadowOnScrollDirective,
  SidebarBrandComponent,
  SidebarComponent,
  SidebarFooterComponent,
  SidebarHeaderComponent,
  SidebarNavComponent,
  SidebarToggleDirective,
  SidebarTogglerDirective
} from '@coreui/angular';

import { DefaultFooterComponent, DefaultHeaderComponent } from './';
import { navItems } from './_nav';
import { ROLES } from '../../app.routes';
import { KeycloakAuthService } from '../../core/auth/keycloak-auth.service';

function isOverflown(element: HTMLElement) {
  return (
    element.scrollHeight > element.clientHeight ||
    element.scrollWidth > element.clientWidth
  );
}

@Component({
  selector: 'app-dashboard',
  templateUrl: './default-layout.component.html',
  styleUrls: ['./default-layout.component.scss'],
  imports: [
    SidebarComponent,
    SidebarHeaderComponent,
    SidebarBrandComponent,
    SidebarNavComponent,
    SidebarFooterComponent,
    SidebarToggleDirective,
    SidebarTogglerDirective,
    ContainerComponent,
    DefaultFooterComponent,
    DefaultHeaderComponent,
    NgScrollbar,
    NgScrollHoverVisibility,
    RouterOutlet,
    RouterLink,
    ShadowOnScrollDirective
  ]
})
export class DefaultLayoutComponent {
  private auth = inject(KeycloakAuthService);

  // on cache les pages interdites au rôle connecté et les outils techniques (ADMIN uniquement)
  readonly navItems = computed(() => {
    const visible = navItems.filter(item => {
      if (item.adminOnly && !this.auth.isAdmin()) return false;
      if (item.roles && !this.auth.hasAnyRole(item.roles)) return false;
      const page = String(item.url ?? '').slice(1) as keyof typeof ROLES;
      return this.auth.hasAnyRole(ROLES[page]);
    });
    // supprime les titres de section qui n'ont plus aucun élément visible
    return visible.filter((item, i) => !item.title || visible.slice(i + 1).some(next => !next.title));
  });
}
