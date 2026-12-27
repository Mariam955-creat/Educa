import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { returnUrl } from './return-url';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './login.component.html',
  styleUrl: './auth.scss',
})
export class LoginComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly i18n = inject(TranslateService);

  readonly form = this.fb.nonNullable.group({
    // Email, ou identifiant d'un compte élève (« CODE-MATRICULE »)
    email: ['', [Validators.required, Validators.maxLength(255)]],
    password: ['', [Validators.required]],
  });

  readonly error = signal<string | null>(null);
  readonly loading = signal(false);

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);

    const { email, password } = this.form.getRawValue();
    this.auth.login(email, password).subscribe({
      next: (res) =>
        this.router.navigateByUrl(
          res?.user?.mustChangePassword ? '/account/security' : (returnUrl(this.route) ?? this.auth.homePathForRole()),
        ),
      error: (err: { status?: number; error?: { code?: string; details?: { school?: string } } }) => {
        const code = err?.error?.code;
        this.error.set(
          code === 'SCHOOL_ACCOUNT_SUSPENDED' || code === 'SCHOOL_ACCOUNT_ARCHIVED'
            ? this.i18n.instant(code === 'SCHOOL_ACCOUNT_SUSPENDED' ? 'auth.login.schoolSuspended' : 'auth.login.schoolArchived',
                { school: err.error?.details?.school ?? '' })
            : this.i18n.instant(err?.status === 401 ? 'auth.login.errorCredentials' : 'auth.login.errorServer'),
        );
        this.loading.set(false);
      },
    });
  }
}
