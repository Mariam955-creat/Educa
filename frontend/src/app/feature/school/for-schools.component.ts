import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { switchMap } from 'rxjs';

import { AuthService } from '../../core/auth/auth.service';
import { SchoolApiService } from '../../core/school/school-api.service';
import { LicensePlan } from '../../core/school/school.models';
import { TestimonialListComponent } from '../../shared/testimonial/testimonial-list.component';
import { SchoolPlansComponent } from './school-plans.component';

/** Offre publique « Écoles » : atouts, formules, et inscription d'une école par un utilisateur connecté. */
@Component({
  selector: 'app-for-schools',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, SchoolPlansComponent, TestimonialListComponent],
  template: `
    <section class="hero">
      <div class="hero-inner">
        <h1>{{ 'school.offer.title' | translate }}</h1>
        <p class="lead">{{ 'school.offer.lead' | translate }}</p>
      </div>
    </section>

    <section class="page">
      <ul class="benefits">
        @for (b of benefits; track b) {
          <li class="card">
            <strong>{{ 'school.offer.benefits.' + b + '.title' | translate }}</strong>
            <span class="muted">{{ 'school.offer.benefits.' + b + '.text' | translate }}</span>
          </li>
        }
      </ul>

      <h2>{{ 'school.offer.plansTitle' | translate }}</h2>
      <app-school-plans [plans]="plans()" actionKey="school.offer.choose" (choose)="choose($event)" />
      <p class="muted small">{{ 'school.offer.custom' | translate }}</p>

      <h2 id="register">{{ 'school.register.title' | translate }}</h2>
      @if (!auth.isAuthenticated()) {
        <div class="card">
          <p>{{ 'school.register.needAccount' | translate }}</p>
          <div class="form-actions">
            <a class="btn primary" routerLink="/register" [queryParams]="{ returnUrl: '/for-schools' }">{{ 'nav.register' | translate }}</a>
            <a class="btn" routerLink="/login" [queryParams]="{ returnUrl: '/for-schools' }">{{ 'nav.login' | translate }}</a>
          </div>
        </div>
      } @else if (auth.hasRole('SCHOOL_ADMIN')) {
        <div class="card">
          <p>{{ 'school.register.alreadyManager' | translate }}</p>
          <a class="btn primary" routerLink="/my-school">{{ 'school.my.nav' | translate }}</a>
        </div>
      } @else {
        <form class="card" [formGroup]="form" (ngSubmit)="register()">
          <p class="muted">{{ 'school.register.intro' | translate }}</p>
          <div class="grid">
            <label>{{ 'admin.schools.name' | translate }} *<input formControlName="name" maxlength="200" autocomplete="organization" /></label>
            <label>
              {{ 'admin.schools.code' | translate }} *<input formControlName="code" maxlength="10" />
              <small>{{ 'school.register.codeHint' | translate }}</small>
            </label>
            <label>{{ 'admin.schools.city' | translate }}<input formControlName="city" maxlength="100" /></label>
            <label>{{ 'admin.schools.country' | translate }}<input formControlName="country" maxlength="100" /></label>
            <label>{{ 'admin.schools.contactEmail' | translate }}<input type="email" formControlName="contactEmail" maxlength="255" /></label>
            <label>{{ 'admin.schools.phone' | translate }}<input formControlName="phone" maxlength="40" autocomplete="tel" /></label>
          </div>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="form.invalid || busy()">{{ 'school.register.submit' | translate }}</button>
            @if (error(); as e) {
              <span class="error" role="alert">{{ e }}</span>
            }
          </div>
        </form>
      }

      <app-testimonial-list class="testimonials" audience="SCHOOL" titleKey="testimonial.list.schools" [max]="3" [showAllLink]="false" />
    </section>
  `,
  styleUrl: './school-pages.scss',
  styles: `
    .testimonials { display: block; margin-top: 2.5rem; }
    .benefits { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(230px, 100%), 1fr)); gap: 1rem;
      margin: 0; padding: 0; list-style: none; }
    .benefits li { display: flex; flex-direction: column; gap: 0.35rem; }
    .small { margin-top: 0.75rem; font-size: 0.85rem; }
  `,
})
export class ForSchoolsComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  readonly auth = inject(AuthService);

  readonly benefits = ['students', 'levels', 'tracking', 'noCard'] as const;
  readonly plans = signal<LicensePlan[]>([]);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    code: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9]{2,10}$/)]],
    city: [''],
    country: [''],
    contactEmail: ['', Validators.email],
    phone: [''],
  });

  ngOnInit(): void {
    this.api.plans().subscribe({ next: (plans) => this.plans.set(plans), error: () => this.plans.set([]) });
  }

  /** Une formule choisie : le gestionnaire la règle dans son espace, les autres sont menés au formulaire. */
  choose(_plan: LicensePlan): void {
    if (this.auth.hasRole('SCHOOL_ADMIN')) {
      void this.router.navigateByUrl('/my-school');
      return;
    }
    document.getElementById('register')?.scrollIntoView({ behavior: 'smooth' });
  }

  register(): void {
    this.busy.set(true);
    this.error.set(null);
    // Le rôle de gestionnaire n'est dans la session qu'après rafraîchissement du jeton
    this.api
      .registerSchool(this.form.getRawValue())
      .pipe(switchMap(() => this.auth.refresh()))
      .subscribe({
        next: () => void this.router.navigateByUrl('/my-school'),
        error: (err: HttpErrorResponse) => {
          this.busy.set(false);
          this.error.set(err.error?.message ?? this.translate.instant('school.register.error'));
        },
      });
  }
}
