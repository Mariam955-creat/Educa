import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { RoleName } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { countryOptions } from '../../core/i18n/countries';
import { AppLang, LanguageService } from '../../core/i18n/language.service';
import { BecomeInstructorComponent } from './become-instructor.component';

const ROLE_KEYS: Record<RoleName, string> = {
  LEARNER: 'userMenu.roleLearner',
  INSTRUCTOR: 'userMenu.roleInstructor',
  ADMIN: 'userMenu.roleAdmin',
  SCHOOL_ADMIN: 'userMenu.roleSchoolAdmin',
};

const PHONE_PATTERN = /^[+0-9 ().-]{6,30}$/;

/**
 * Section « Mon profil » : identité (nom, titre, biographie), coordonnées (téléphone, pays) et préférences
 * (langue). Le mot de passe se change dans « Sécurité du compte ».
 */
@Component({
  selector: 'app-account-profile',
  imports: [ReactiveFormsModule, TranslatePipe, BecomeInstructorComponent],
  templateUrl: './account-profile.component.html',
  styleUrl: './account-profile.component.scss',
})
export class AccountProfileComponent {
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  readonly auth = inject(AuthService);
  readonly lang = inject(LanguageService);

  private readonly user = this.auth.user();

  readonly form = this.fb.nonNullable.group({
    fullName: [this.user?.fullName ?? '', [Validators.required, Validators.maxLength(150)]],
    headline: [this.user?.headline ?? '', [Validators.maxLength(120)]],
    bio: [this.user?.bio ?? '', [Validators.maxLength(1000)]],
    phone: [this.user?.phone ?? '', [Validators.pattern(PHONE_PATTERN)]],
    country: [this.user?.country ?? ''],
  });

  readonly saving = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  readonly roleKeys = computed(() => (this.auth.user()?.roles ?? []).map((r) => ROLE_KEYS[r]));
  readonly isInstructor = computed(() => this.auth.hasAnyRole(['INSTRUCTOR', 'ADMIN']));
  readonly countries = computed(() => countryOptions(this.lang.current()));

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const raw = this.form.getRawValue();
    this.saving.set(true);
    // Chaînes vides envoyées telles quelles : le serveur efface alors le champ
    this.auth
      .updateProfile({
        fullName: raw.fullName.trim(),
        headline: raw.headline.trim(),
        bio: raw.bio.trim(),
        phone: raw.phone.trim(),
        country: raw.country,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.form.markAsPristine();
          this.flash(this.translate.instant('account.saved'));
        },
        error: (err: HttpErrorResponse) => {
          this.saving.set(false);
          this.flash(err.error?.message ?? this.translate.instant('account.saveError'), true);
        },
      });
  }

  changeLang(code: string): void {
    this.lang.set(code as AppLang);
  }

  private flash(text: string, isError = false): void {
    this.message.set(text);
    this.messageIsError.set(isError);
    setTimeout(() => this.message.set(null), 3500);
  }
}
