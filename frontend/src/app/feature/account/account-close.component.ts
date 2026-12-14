import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { PasswordFieldComponent } from '../../shared/password/password-field.component';

/** Section « Clôturer le compte » : conséquences, puis confirmation par le mot de passe. */
@Component({
  selector: 'app-account-close',
  imports: [ReactiveFormsModule, TranslatePipe, PasswordFieldComponent],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.close' | translate }}</h1>
      @if (auth.hasRole('ADMIN')) {
        <p class="card">{{ 'settings.close.admin' | translate }}</p>
      } @else {
        <form class="card" [formGroup]="form" (ngSubmit)="close()" novalidate>
          <strong>{{ 'settings.close.warning' | translate }}</strong>
          <ul>
            <li>{{ 'settings.close.login' | translate }}</li>
            <li>{{ 'settings.close.courses' | translate }}</li>
            @if (auth.hasRole('INSTRUCTOR')) {
              <li>{{ 'settings.close.instructor' | translate }}</li>
            }
            <li>{{ 'settings.close.restore' | translate }}</li>
          </ul>
          <label for="close-password">{{ 'settings.close.password' | translate }}</label>
          <app-password-field inputId="close-password" [control]="form.controls.password" autocomplete="current-password" />
          @if (error()) {
            <p class="flash error" role="alert">{{ error() }}</p>
          }
          <div class="actions">
            <button type="submit" class="danger" [disabled]="closing() || form.invalid">
              {{ 'account.nav.close' | translate }}
            </button>
          </div>
        </form>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountCloseComponent {
  private readonly translate = inject(TranslateService);
  readonly auth = inject(AuthService);

  readonly form = inject(FormBuilder).nonNullable.group({ password: ['', [Validators.required]] });
  readonly closing = signal(false);
  readonly error = signal<string | null>(null);

  close(): void {
    if (this.form.invalid) return;
    this.closing.set(true);
    this.error.set(null);
    this.auth.closeAccount(this.form.getRawValue().password).subscribe({
      error: (err: HttpErrorResponse) => {
        this.closing.set(false);
        this.error.set(err.error?.message ?? this.translate.instant('settings.error'));
      },
    });
  }
}
