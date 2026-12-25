import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { CreateLicenseValue, LicensePlan, SchoolDetail, SchoolLicense } from '../../core/school/school.models';

/**
 * Fiche d'une école : coordonnées, suspension, licences (en cours, à venir, passées). L'admin saisit une licence
 * (formule ou sur mesure : essai offert, virement, partenariat), la suspend, la prolonge ou change ses places.
 */
@Component({
  selector: 'app-admin-school-detail',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, LocalDatePipe, MoneyPipe],
  template: `
    <section class="page">
      <a class="back" routerLink="/admin/schools">‹ {{ 'admin.nav.schools' | translate }}</a>

      @if (message(); as m) {
        <p class="flash" [class.ok-flash]="!m.error">{{ m.text }}</p>
      }

      @if (school(); as s) {
        <div class="head">
          <div>
            <h1>{{ s.name }} <code>{{ s.code }}</code></h1>
            <p class="subtitle">
              <span class="badge" [class.ok]="s.status === 'ACTIVE'" [class.ko]="s.status !== 'ACTIVE'">
                {{ 'admin.schools.status.' + s.status | translate }}
              </span>
              @if (s.currentLicense; as l) {
                {{ 'admin.schools.currentLicense' | translate: { seats: l.seats, date: (l.endsAt | localDate: 'long' : lang.current()) } }}
              } @else {
                {{ 'admin.schools.noLicense' | translate }}
              }
            </p>
          </div>
          <div class="actions">
            <button type="button" [class.danger]="s.status === 'ACTIVE'" [disabled]="busy()" (click)="toggleStatus(s)">
              {{ (s.status === 'ACTIVE' ? 'admin.schools.suspend' : 'admin.schools.reactivate') | translate }}
            </button>
          </div>
        </div>

        <h2>{{ 'admin.schools.info' | translate }}</h2>
        <form class="grid card" [formGroup]="infoForm" (ngSubmit)="saveInfo(s)">
          <label>{{ 'admin.schools.name' | translate }} *<input formControlName="name" maxlength="200" /></label>
          <label>{{ 'admin.schools.city' | translate }}<input formControlName="city" maxlength="100" /></label>
          <label>{{ 'admin.schools.country' | translate }}<input formControlName="country" maxlength="100" /></label>
          <label>{{ 'admin.schools.contactEmail' | translate }}<input type="email" formControlName="contactEmail" maxlength="255" /></label>
          <label>{{ 'admin.schools.phone' | translate }}<input formControlName="phone" maxlength="40" /></label>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="infoForm.invalid || infoForm.pristine || busy()">{{ 'common.save' | translate }}</button>
          </div>
        </form>

        <h2>{{ 'admin.schools.manager' | translate }}</h2>
        <div class="card manager">
          <p>
            @if (s.managerName) {
              <strong>{{ s.managerName }}</strong> · {{ s.managerEmail }}
            } @else {
              <span class="muted">{{ 'admin.schools.noManager' | translate }}</span>
            }
          </p>
          <form class="inline" (ngSubmit)="assignManager(s)">
            <input type="email" name="managerEmail" [value]="managerEmail()" (input)="managerEmail.set($any($event.target).value)"
              [placeholder]="'admin.schools.managerEmail' | translate" [attr.aria-label]="'admin.schools.managerEmail' | translate" />
            <button type="submit" [disabled]="!managerEmail().includes('@') || busy()">{{ 'admin.schools.assignManager' | translate }}</button>
          </form>
          <p class="muted hint">{{ 'admin.schools.managerHint' | translate }}</p>
        </div>

        <h2>{{ 'admin.schools.licenses' | translate }}</h2>
        @if (s.licenses.length === 0) {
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
                  <th></th>
                </tr>
              </thead>
              <tbody>
                @for (l of s.licenses; track l.id) {
                  <tr>
                    <td>
                      {{ planLabel(l.planCode) }}
                      <small class="place">{{ 'admin.schools.source.' + l.source | translate }}@if (l.note) { · {{ l.note }} }</small>
                    </td>
                    <td class="num">
                      @if (editing() === l.id) {
                        <input class="small" type="number" min="1" [value]="editSeats()" (input)="editSeats.set($any($event.target).value)" />
                      } @else {
                        {{ l.seats }}
                      }
                    </td>
                    <td>
                      {{ l.startsAt | localDate: 'long' : lang.current() }} →
                      @if (editing() === l.id) {
                        <input class="small" type="date" [value]="editEnds()" (input)="editEnds.set($any($event.target).value)" />
                      } @else {
                        {{ l.endsAt | localDate: 'long' : lang.current() }}
                      }
                    </td>
                    <td class="num">{{ l.price | money: 'EUR' : lang.current() }}</td>
                    <td>
                      <span class="badge" [class.ok]="l.current" [class.ko]="l.status === 'SUSPENDED'" [class.info]="!l.current && l.status === 'ACTIVE'">
                        {{ licenseState(l) | translate }}
                      </span>
                    </td>
                    <td class="row-actions">
                      @if (editing() === l.id) {
                        <button type="button" (click)="editing.set(null)">{{ 'trash.cancel' | translate }}</button>
                        <button type="button" class="primary" [disabled]="busy()" (click)="saveLicense(l)">{{ 'common.save' | translate }}</button>
                      } @else {
                        <button type="button" (click)="startEdit(l)">{{ 'admin.schools.edit' | translate }}</button>
                        <button type="button" [class.danger]="l.status === 'ACTIVE'" [disabled]="busy()" (click)="toggleLicense(l)">
                          {{ (l.status === 'ACTIVE' ? 'admin.schools.suspend' : 'admin.schools.reactivate') | translate }}
                        </button>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }

        <h3>{{ 'admin.schools.addLicense' | translate }}</h3>
        <form class="grid card" [formGroup]="licenseForm" (ngSubmit)="addLicense(s)">
          <label>{{ 'admin.schools.plan' | translate }}
            <select formControlName="planCode" (change)="applyPlan()">
              <option value="">{{ 'admin.schools.custom' | translate }}</option>
              @for (p of plans(); track p.code) {
                <option [value]="p.code">{{ planLabel(p.code) }} — {{ 'admin.schools.seats' | translate: { count: p.seats } }}</option>
              }
            </select>
          </label>
          <label>{{ 'admin.schools.seatsHeader' | translate }}<input type="number" min="1" formControlName="seats" /></label>
          <label>{{ 'admin.schools.durationDays' | translate }}<input type="number" min="1" formControlName="durationDays" /></label>
          <label>{{ 'admin.schools.price' | translate }} (€)<input type="number" min="0" step="0.01" formControlName="price" /></label>
          <label>{{ 'admin.schools.startsAt' | translate }}
            <input type="date" formControlName="startsAt" />
            <small class="muted">{{ 'admin.schools.startsAtHint' | translate }}</small>
          </label>
          <label>{{ 'admin.schools.note' | translate }}<input formControlName="note" maxlength="500" [placeholder]="'admin.schools.notePlaceholder' | translate" /></label>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="!canAddLicense() || busy()">{{ 'admin.schools.addLicense' | translate }}</button>
          </div>
        </form>
      } @else if (loading()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './admin-shared.scss',
  styles: `
    .back { display: inline-block; margin-bottom: 0.75rem; font-size: 0.85rem; text-decoration: none; }
    h1 code { font-size: 0.9rem; font-weight: 600; color: var(--muted); }
    h2 { margin: 1.5rem 0 0.6rem; font-size: 1.1rem; }
    h3 { margin: 1.25rem 0 0.6rem; font-size: 1rem; }
    .subtitle { display: flex; flex-wrap: wrap; align-items: center; gap: 0.5rem; }
    .flash.ok-flash { border-color: #a7f3d0; background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .card { padding: 1rem; border: 1px solid var(--border); border-radius: 12px; background: var(--surface); }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(220px, 100%), 1fr)); gap: 0.75rem 1rem; }
    .grid label { display: flex; flex-direction: column; gap: 0.3rem; font-size: 0.85rem; font-weight: 600; }
    .grid input, .grid select { padding: 0.5rem 0.65rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; font-weight: 400; }
    .grid small { font-weight: 400; font-size: 0.75rem; }
    .form-actions { display: flex; align-items: flex-end; }
    button { padding: 0.45rem 0.8rem; border: 1px solid var(--border); border-radius: 8px; background: transparent; color: inherit; font: inherit; font-size: 0.85rem; font-weight: 600; cursor: pointer; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
    button.primary { border-color: var(--accent, #2563eb); background: var(--accent, #2563eb); color: #fff; }
    button.danger { border-color: #fecaca; color: var(--danger, #b91c1c); }
    .row-actions { display: flex; gap: 0.4rem; justify-content: flex-end; white-space: nowrap; }
    .place { display: block; color: var(--muted); font-size: 0.78rem; }
    .manager p { margin: 0 0 0.6rem; }
    .inline { display: flex; flex-wrap: wrap; gap: 0.5rem; }
    .inline input { flex: 1 1 16rem; padding: 0.45rem 0.65rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; }
    .hint { margin: 0.5rem 0 0; font-size: 0.8rem; }
    input.small { width: 8.5rem; padding: 0.3rem 0.45rem; border: 1px solid var(--border); border-radius: 6px; font: inherit; }
  `,
})
export class AdminSchoolDetailComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  readonly lang = inject(LanguageService);

  readonly school = signal<SchoolDetail | null>(null);
  readonly plans = signal<LicensePlan[]>([]);
  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly editing = signal<number | null>(null);
  readonly editSeats = signal('');
  readonly editEnds = signal('');
  readonly managerEmail = signal('');
  readonly message = signal<{ text: string; error: boolean } | null>(null);
  private readonly licenseValue = signal<CreateLicenseValue>({});

  readonly infoForm = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    city: [''],
    country: [''],
    contactEmail: ['', Validators.email],
    phone: [''],
  });

  readonly licenseForm = this.fb.group({
    planCode: [''],
    seats: [null as number | null, Validators.min(1)],
    durationDays: [null as number | null, Validators.min(1)],
    price: [null as number | null, Validators.min(0)],
    startsAt: [''],
    note: [''],
  });

  /** Formule choisie, ou places et durée saisies (licence sur mesure). */
  readonly canAddLicense = computed(() => {
    const v = this.licenseValue();
    return !!v.planCode || (!!v.seats && v.seats > 0 && !!v.durationDays && v.durationDays > 0);
  });

  private id = 0;

  ngOnInit(): void {
    this.id = Number(this.route.snapshot.paramMap.get('id'));
    this.licenseForm.valueChanges.subscribe((v) =>
      this.licenseValue.set({
        planCode: v.planCode || undefined,
        seats: v.seats ?? undefined,
        durationDays: v.durationDays ?? undefined,
      }),
    );
    this.api.adminPlans().subscribe((plans) => this.plans.set(plans));
    this.api.school(this.id).subscribe({
      next: (s) => this.show(s),
      error: () => this.loading.set(false),
    });
  }

  planLabel(code: string | null): string {
    return this.translate.instant(code ? `school.plans.${code}` : 'admin.schools.custom');
  }

  licenseState(l: SchoolLicense): string {
    if (l.status === 'SUSPENDED') return 'admin.schools.licenseState.suspended';
    if (l.current) return 'admin.schools.licenseState.current';
    return new Date(l.startsAt) > new Date() ? 'admin.schools.licenseState.upcoming' : 'admin.schools.licenseState.expired';
  }

  /** Une formule choisie pré-remplit places, durée et prix (modifiables). */
  applyPlan(): void {
    const plan = this.plans().find((p) => p.code === this.licenseForm.value.planCode);
    if (plan) {
      this.licenseForm.patchValue({ seats: plan.seats, durationDays: plan.durationDays, price: plan.price });
    }
  }

  saveInfo(s: SchoolDetail): void {
    this.run(this.api.updateSchool(s.id, this.infoForm.getRawValue()), 'admin.schools.saved');
  }

  assignManager(s: SchoolDetail): void {
    this.run(this.api.setManager(s.id, this.managerEmail().trim()), 'admin.schools.managerSaved', () => this.managerEmail.set(''));
  }

  toggleStatus(s: SchoolDetail): void {
    this.run(this.api.updateSchool(s.id, { status: s.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE' }), 'admin.schools.saved');
  }

  addLicense(s: SchoolDetail): void {
    const v = this.licenseForm.value;
    const body: CreateLicenseValue = {
      planCode: v.planCode || undefined,
      seats: v.seats ?? undefined,
      durationDays: v.durationDays ?? undefined,
      price: v.price ?? undefined,
      startsAt: v.startsAt ? new Date(`${v.startsAt}T00:00:00`).toISOString() : undefined,
      note: v.note?.trim() || undefined,
    };
    this.run(this.api.addLicense(s.id, body), 'admin.schools.licenseAdded', () =>
      this.licenseForm.reset({ planCode: '', seats: null, durationDays: null, price: null, startsAt: '', note: '' }),
    );
  }

  toggleLicense(l: SchoolLicense): void {
    this.run(this.api.updateLicense(l.id, { status: l.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE' }), 'admin.schools.saved');
  }

  startEdit(l: SchoolLicense): void {
    this.editSeats.set(String(l.seats));
    this.editEnds.set(l.endsAt.slice(0, 10));
    this.editing.set(l.id);
  }

  saveLicense(l: SchoolLicense): void {
    const seats = this.editSeats();
    const endsAt = this.editEnds();
    const body: { seats?: number; endsAt?: string } = {};
    if (Number(seats) > 0 && Number(seats) !== l.seats) body.seats = Number(seats);
    // Fin de licence : fin de la journée choisie (heure locale)
    if (endsAt && endsAt !== l.endsAt.slice(0, 10)) body.endsAt = new Date(`${endsAt}T23:59:59`).toISOString();
    this.run(this.api.updateLicense(l.id, body), 'admin.schools.saved', () => this.editing.set(null));
  }

  private run(request: ReturnType<SchoolApiService['school']>, successKey: string, after?: () => void): void {
    this.busy.set(true);
    request.subscribe({
      next: (s) => {
        this.show(s);
        this.busy.set(false);
        after?.();
        this.flash(this.translate.instant(successKey), false);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.flash(err.error?.message ?? this.translate.instant('admin.users.updateError'), true);
      },
    });
  }

  private show(s: SchoolDetail): void {
    this.school.set(s);
    this.loading.set(false);
    this.infoForm.reset({
      name: s.name,
      city: s.city ?? '',
      country: s.country ?? '',
      contactEmail: s.contactEmail ?? '',
      phone: s.phone ?? '',
    });
  }

  private flash(text: string, error: boolean): void {
    this.message.set({ text, error });
    setTimeout(() => this.message.set(null), 4000);
  }
}
