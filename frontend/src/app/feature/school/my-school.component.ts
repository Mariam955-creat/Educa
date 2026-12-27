import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { LicensePlan, MySchool } from '../../core/school/school.models';
import { SchoolDashboardComponent } from './school-dashboard.component';
import { SchoolHandoverComponent } from './school-handover.component';
import { SchoolPlansComponent } from './school-plans.component';

/**
 * Espace du gestionnaire d'école : licence en cours, essai gratuit ou paiement d'une formule (Stripe), historique
 * des licences, coordonnées de l'école. Les factures sont dans « Mes achats ».
 */
@Component({
  selector: 'app-my-school',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, LocalDatePipe, MoneyPipe, SchoolPlansComponent, SchoolDashboardComponent, SchoolHandoverComponent],
  template: `
    <section class="page">
      @if (notice(); as n) {
        <p class="notice" [class.ok]="n === 'success'" role="status">{{ 'school.my.payment.' + n | translate }}</p>
      }
      @if (error(); as e) {
        <p class="notice" role="alert">{{ e }}</p>
      }

      @if (data(); as d) {
        <header class="head">
          <h1>{{ d.school.name }} <code>{{ d.school.code }}</code></h1>
          <span class="badge" [class.ko]="d.school.status !== 'ACTIVE'">{{ 'admin.schools.status.' + d.school.status | translate }}</span>
        </header>
        @if (d.school.status !== 'ACTIVE') {
          <p class="notice">{{ 'school.my.suspended' | translate }}</p>
        }

        <div class="card current">
          @if (d.school.currentLicense; as l) {
            <span class="label">{{ 'school.my.currentLicense' | translate }}</span>
            <strong>{{ (l.planCode ? 'school.plans.' + l.planCode : 'school.my.customPlan') | translate }}</strong>
            <span>{{ 'school.offer.seats' | translate: { seats: l.seats } }} ·
              {{ 'school.my.until' | translate: { date: (l.endsAt | localDate: 'long' : lang.current()) } }}</span>
          } @else {
            <strong>{{ 'school.my.noLicense' | translate }}</strong>
            <span class="muted">{{ 'school.my.noLicenseHint' | translate }}</span>
          }
        </div>

        <div class="card students">
          <div>
            <strong>{{ 'school.students.title' | translate }}</strong>
            <span class="muted">{{ 'school.students.seats' | translate: { used: d.usedSeats, total: d.school.currentLicense?.seats ?? 0 } }}</span>
          </div>
          <a class="btn primary" routerLink="/my-school/students">{{ 'school.my.manageStudents' | translate }}</a>
        </div>

        @if (d.usedSeats > 0) {
          <app-school-dashboard />
        }

        @if (d.school.status === 'ACTIVE') {
          <h2>{{ (d.school.currentLicense ? 'school.my.renewTitle' : 'school.my.chooseTitle') | translate }}</h2>
          @if (d.school.currentLicense) {
            <p class="muted">{{ 'school.my.renewHint' | translate }}</p>
          }
          <app-school-plans [plans]="plans()" actionKey="school.my.buy" [showTrial]="d.trialAvailable"
            [heldSeats]="d.school.currentLicense?.seats ?? 0" [busy]="busy()" (choose)="choose($event)" />
        }

        <h2>{{ 'admin.schools.licenses' | translate }}</h2>
        @if (d.school.licenses.length === 0) {
          <p class="muted">{{ 'admin.schools.noLicenses' | translate }}</p>
        } @else {
          <div class="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>{{ 'admin.schools.plan' | translate }}</th>
                  <th class="num">{{ 'admin.schools.seatsHeader' | translate }}</th>
                  <th>{{ 'admin.schools.period' | translate }}</th>
                  <th class="num">{{ 'admin.schools.price' | translate }}</th>
                  <th>{{ 'admin.users.headerStatus' | translate }}</th>
                </tr>
              </thead>
              <tbody>
                @for (l of d.school.licenses; track l.id) {
                  <tr>
                    <td [attr.data-label]="'admin.schools.plan' | translate">{{ (l.planCode ? 'school.plans.' + l.planCode : 'school.my.customPlan') | translate }}</td>
                    <td class="num" [attr.data-label]="'admin.schools.seatsHeader' | translate">{{ l.seats }}</td>
                    <td [attr.data-label]="'admin.schools.period' | translate">
                      {{ l.startsAt | localDate: 'short' : lang.current() }} → {{ l.endsAt | localDate: 'short' : lang.current() }}
                    </td>
                    <td class="num" [attr.data-label]="'admin.schools.price' | translate">{{ l.price | money: 'EUR' : lang.current() }}</td>
                    <td [attr.data-label]="'admin.users.headerStatus' | translate">
                      <span class="badge" [class.ko]="!l.current">{{ (l.current ? 'school.my.active' : 'school.my.inactive') | translate }}</span>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <p class="muted small">{{ 'school.my.invoicesHint' | translate }}</p>
        }

        <app-school-handover [hasLicense]="!!d.school.currentLicense" />

        <h2>{{ 'admin.schools.info' | translate }}</h2>
        <form class="card" [formGroup]="form" (ngSubmit)="save()">
          <div class="grid">
            <label>{{ 'admin.schools.name' | translate }} *<input formControlName="name" maxlength="200" /></label>
            <label>{{ 'admin.schools.city' | translate }}<input formControlName="city" maxlength="100" /></label>
            <label>{{ 'admin.schools.country' | translate }}<input formControlName="country" maxlength="100" /></label>
            <label>{{ 'admin.schools.contactEmail' | translate }}<input type="email" formControlName="contactEmail" maxlength="255" /></label>
            <label>{{ 'admin.schools.phone' | translate }}<input formControlName="phone" maxlength="40" /></label>
          </div>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="form.invalid || form.pristine || saving()">{{ 'common.save' | translate }}</button>
            @if (saved()) {
              <span class="muted" role="status">{{ 'admin.schools.saved' | translate }}</span>
            }
          </div>
        </form>
      } @else if (!error()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './school-pages.scss',
  styles: `
    .head { display: flex; flex-wrap: wrap; align-items: center; gap: 0.75rem; margin-bottom: 1rem; }
    .head h1 { margin: 0; font-size: 1.6rem; }
    .head code { font-size: 0.95rem; color: var(--muted, #6b7280); }
    .current { display: flex; flex-direction: column; gap: 0.3rem; border-left: 5px solid var(--accent, #2563eb); }
    .current .label { color: var(--muted, #6b7280); font-size: 0.8rem; text-transform: uppercase; }
    .current strong { font-size: 1.15rem; }
    .small { margin-top: 0.6rem; font-size: 0.85rem; }
    .students { display: flex; flex-wrap: wrap; gap: 0.75rem; align-items: center; justify-content: space-between; margin-top: 1rem; }
    .students div { display: flex; flex-direction: column; gap: 0.2rem; }
  `,
})
export class MySchoolComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  readonly lang = inject(LanguageService);

  readonly data = signal<MySchool | null>(null);
  readonly plans = signal<LicensePlan[]>([]);
  readonly busy = signal<string | null>(null);
  readonly saving = signal(false);
  readonly saved = signal(false);
  readonly error = signal<string | null>(null);
  readonly notice = signal<'success' | 'cancelled' | null>(null);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    city: [''],
    country: [''],
    contactEmail: ['', Validators.email],
    phone: [''],
  });

  ngOnInit(): void {
    const payment = this.route.snapshot.queryParamMap.get('payment');
    if (payment === 'success' || payment === 'cancelled') {
      this.notice.set(payment);
    }
    this.api.plans().subscribe({ next: (plans) => this.plans.set(plans), error: () => this.plans.set([]) });
    this.load();
    if (payment === 'success') {
      // La confirmation de Stripe (webhook) peut arriver quelques secondes après le retour sur la page
      const timer = setTimeout(() => this.load(), 4000);
      this.destroyRef.onDestroy(() => clearTimeout(timer));
    }
  }

  choose(plan: LicensePlan): void {
    this.busy.set(plan.code);
    this.error.set(null);
    if (plan.trial) {
      this.api.startTrial().subscribe({
        next: (d) => {
          this.busy.set(null);
          this.show(d);
        },
        error: (err: HttpErrorResponse) => this.fail(err),
      });
      return;
    }
    this.api.checkoutLicense(plan.code).subscribe({
      next: (res) => (window.location.href = res.checkoutUrl),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  save(): void {
    this.saving.set(true);
    this.saved.set(false);
    this.api.updateMySchool(this.form.getRawValue()).subscribe({
      next: (d) => {
        this.saving.set(false);
        this.saved.set(true);
        this.show(d);
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.fail(err);
      },
    });
  }

  private load(): void {
    this.api.mySchool().subscribe({
      next: (d) => this.show(d),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private show(d: MySchool): void {
    this.data.set(d);
    const s = d.school;
    this.form.reset({
      name: s.name,
      city: s.city ?? '',
      country: s.country ?? '',
      contactEmail: s.contactEmail ?? '',
      phone: s.phone ?? '',
    });
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(null);
    this.error.set(err.error?.message ?? this.translate.instant('school.my.error'));
  }
}
