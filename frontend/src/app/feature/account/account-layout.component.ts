import { Component, computed, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import { DrawerLayoutComponent, DrawerLink } from '../../shared/drawer-layout/drawer-layout.component';

/** Espace « Mon compte » : tiroir (sections de l'utilisateur) + section courante (routes enfants). */
@Component({
  selector: 'app-account-layout',
  imports: [RouterOutlet, DrawerLayoutComponent],
  template: `
    <app-drawer-layout titleKey="account.title" [links]="visibleLinks()" [footerLinks]="footerLinks()">
      <router-outlet />
    </app-drawer-layout>
  `,
})
export class AccountLayoutComponent {
  private readonly auth = inject(AuthService);

  private readonly publicProfilePath = `/users/${this.auth.user()?.id}`;

  readonly links: DrawerLink[] = [
    { path: 'overview', icon: '📊', labelKey: 'account.nav.overview' },
    { path: 'courses', icon: '📚', labelKey: 'account.nav.courses', headingKey: 'account.nav.learning' },
    { path: 'certificates', icon: '🎓', labelKey: 'account.nav.certificates' },
    { path: 'invoices', icon: '🧾', labelKey: 'account.nav.invoices' },
    { path: 'reviews', icon: '⭐', labelKey: 'account.nav.reviews' },
    { path: 'testimonial', icon: '💬', labelKey: 'account.nav.testimonial' },
    { path: this.publicProfilePath, icon: '🪪', labelKey: 'account.nav.publicProfile', headingKey: 'account.nav.settings' },
    { path: 'profile', icon: '👤', labelKey: 'account.nav.profile' },
    { path: 'photo', icon: '📷', labelKey: 'account.nav.photo' },
    { path: 'security', icon: '🔒', labelKey: 'account.nav.security' },
    { path: 'subscription', icon: '🔁', labelKey: 'account.nav.subscription' },
    { path: 'payment-methods', icon: '💳', labelKey: 'account.nav.paymentMethods' },
    { path: 'privacy', icon: '🛡️', labelKey: 'account.nav.privacy' },
    { path: 'notifications', icon: '🔔', labelKey: 'account.nav.notifications' },
    { path: 'close', icon: '🚪', labelKey: 'account.nav.close' },
  ];

  /** Compte élève (licence école) : ni achats, ni avis, ni profil public, ni clôture (le compte est géré par l'école). */
  readonly visibleLinks = computed<DrawerLink[]>(() => {
    if (!this.auth.isSchoolStudent()) return this.links;
    const hidden = new Set(['invoices', 'reviews', 'testimonial', this.publicProfilePath, 'subscription', 'payment-methods', 'privacy', 'close']);
    return this.links
      .filter((l) => !hidden.has(l.path))
      .map((l) => (l.path === 'profile' ? { ...l, headingKey: 'account.nav.settings' } : l));
  });

  readonly footerLinks = computed<DrawerLink[]>(() => [
    ...(this.auth.hasAnyRole(['INSTRUCTOR', 'ADMIN'])
      ? [{ path: '/instructor', icon: '🧑‍🏫', labelKey: 'account.nav.instructorSpace' }]
      : []),
    ...(this.auth.hasRole('ADMIN') ? [{ path: '/admin', icon: '🛠️', labelKey: 'nav.admin' }] : []),
  ]);
}
