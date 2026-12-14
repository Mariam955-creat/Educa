import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { PASSWORD_PATTERN, PasswordFieldComponent, passwordsMatch } from '../../shared/password/password-field.component';

/** Section « Sécurité du compte » : email de connexion, mot de passe, déconnexion des autres appareils. */
@Component({
  selector: 'app-account-security',
  imports: [ReactiveFormsModule, TranslatePipe, PasswordFieldComponent],
  templateUrl: './account-security.component.html',
  styleUrl: './account-profile.component.scss',
})
export class AccountSecurityComponent {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  readonly auth = inject(AuthService);

  readonly passwordForm = this.fb.nonNullable.group(
    {
      currentPassword: ['', [Validators.required]],
      password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(100), Validators.pattern(PASSWORD_PATTERN)]],
      confirmPassword: ['', [Validators.required]],
    },
    { validators: passwordsMatch },
  );

  readonly savingPassword = signal(false);
  readonly passwordError = signal<string | null>(null);
  readonly revoking = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  changePassword(): void {
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    const { currentPassword, password } = this.passwordForm.getRawValue();
    this.savingPassword.set(true);
    this.passwordError.set(null);
    this.auth.changePassword(currentPassword, password).subscribe({
      next: () => {
        this.savingPassword.set(false);
        this.passwordForm.reset();
        this.show('profile.passwordChanged');
      },
      error: (err: HttpErrorResponse) => {
        this.savingPassword.set(false);
        this.passwordError.set(err.error?.message ?? this.translate.instant('settings.error'));
      },
    });
  }

  revokeOthers(): void {
    this.revoking.set(true);
    this.auth.revokeOtherSessions().subscribe({
      next: () => {
        this.revoking.set(false);
        this.show('settings.security.sessionsDone');
      },
      error: () => {
        this.revoking.set(false);
        this.show('settings.error', true);
      },
    });
  }

  private show(key: string, isError = false): void {
    this.message.set(this.translate.instant(key));
    this.messageIsError.set(isError);
  }
}
