import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';

/** Section « Confidentialité » : visibilité du profil public et données enregistrées par Omnia. */
@Component({
  selector: 'app-account-privacy',
  imports: [RouterLink, TranslatePipe],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.privacy' | translate }}</h1>
      @if (status(); as s) {
        <p class="flash" role="status" [class.error]="s === 'error'">
          {{ (s === 'error' ? 'settings.error' : 'settings.saved') | translate }}
        </p>
      }
      @if (auth.user(); as user) {
        <h2>{{ 'settings.privacy.profile' | translate }}</h2>
        <div class="card">
          <label class="check">
            <input
              #box
              type="checkbox"
              [checked]="isInstructor() || user.profilePublic"
              [disabled]="isInstructor() || saving()"
              (change)="setPublic(box)"
            />
            <span>
              {{ 'settings.privacy.show' | translate }}
              <small class="muted">{{ (isInstructor() ? 'settings.privacy.instructor' : 'settings.privacy.showHint') | translate }}</small>
            </span>
          </label>
          <a [routerLink]="['/users', user.id]">{{ 'settings.privacy.preview' | translate }} →</a>
        </div>

        <h2>{{ 'settings.privacy.data' | translate }}</h2>
        <div class="card">
          <ul>
            @for (key of dataKeys; track key) {
              <li>{{ 'settings.privacy.' + key | translate }}</li>
            }
          </ul>
        </div>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountPrivacyComponent {
  readonly auth = inject(AuthService);
  readonly dataKeys = ['dataPrivate', 'dataPublic', 'dataPayment', 'dataChat', 'dataClose'] as const;

  readonly isInstructor = computed(() => this.auth.hasRole('INSTRUCTOR'));
  readonly saving = signal(false);
  readonly status = signal<'saved' | 'error' | null>(null);

  setPublic(box: HTMLInputElement): void {
    const profilePublic = box.checked;
    this.saving.set(true);
    this.auth.updateProfile({ profilePublic }).subscribe({
      next: () => {
        this.saving.set(false);
        this.status.set('saved');
      },
      error: () => {
        this.saving.set(false);
        box.checked = !profilePublic;
        this.status.set('error');
      },
    });
  }
}
