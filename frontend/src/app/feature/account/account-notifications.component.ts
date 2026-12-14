import { Component, inject, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';

/** Section « Préférences de notification » : réception par email, en plus de la cloche de l'en-tête. */
@Component({
  selector: 'app-account-notifications',
  imports: [TranslatePipe],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.notifications' | translate }}</h1>
      @if (status(); as s) {
        <p class="flash" role="status" [class.error]="s === 'error'">
          {{ (s === 'error' ? 'settings.error' : 'settings.saved') | translate }}
        </p>
      }
      @if (auth.user(); as user) {
        <div class="card">
          <label class="check">
            <input #box type="checkbox" [checked]="user.emailNotifications !== false" [disabled]="saving()" (change)="setEmail(box)" />
            <span>
              {{ 'settings.notifications.email' | translate }}
              <small class="muted">{{ 'settings.notifications.emailHint' | translate: { email: user.email } }}</small>
            </span>
          </label>
          <label class="check">
            <input type="checkbox" checked disabled />
            <span>
              {{ 'settings.notifications.app' | translate }}
              <small class="muted">{{ 'settings.notifications.appHint' | translate }}</small>
            </span>
          </label>
        </div>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountNotificationsComponent {
  readonly auth = inject(AuthService);
  readonly saving = signal(false);
  readonly status = signal<'saved' | 'error' | null>(null);

  setEmail(box: HTMLInputElement): void {
    const emailNotifications = box.checked;
    this.saving.set(true);
    this.auth.updateProfile({ emailNotifications }).subscribe({
      next: () => {
        this.saving.set(false);
        this.status.set('saved');
      },
      error: () => {
        this.saving.set(false);
        box.checked = !emailNotifications;
        this.status.set('error');
      },
    });
  }
}
