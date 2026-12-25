import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { SchoolSummary } from '../../core/school/school.models';
import { PagerComponent } from '../../shared/pager/pager.component';

const PAGE_SIZE = 20;

/** Écoles titulaires (ou non) d'une licence : recherche, création, accès à la fiche de chaque école. */
@Component({
  selector: 'app-admin-schools',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, LocalDatePipe, PagerComponent],
  template: `
    <section class="page">
      <div class="head">
        <div>
          <h1>{{ 'admin.nav.schools' | translate }}</h1>
          <p class="subtitle">{{ 'admin.schools.subtitle' | translate: { count: total() } }}</p>
        </div>
        <div class="actions">
          <button type="button" class="primary" (click)="creating.set(!creating())">
            {{ (creating() ? 'trash.cancel' : 'admin.schools.add') | translate }}
          </button>
        </div>
      </div>

      @if (message()) {
        <p class="flash">{{ message() }}</p>
      }

      @if (creating()) {
        <form class="create" [formGroup]="form" (ngSubmit)="create()">
          <label>{{ 'admin.schools.name' | translate }} *
            <input formControlName="name" maxlength="200" />
          </label>
          <label>{{ 'admin.schools.code' | translate }} *
            <input formControlName="code" maxlength="10" [placeholder]="'admin.schools.codePlaceholder' | translate" />
            <small class="muted">{{ 'admin.schools.codeHint' | translate }}</small>
          </label>
          <label>{{ 'admin.schools.city' | translate }}
            <input formControlName="city" maxlength="100" />
          </label>
          <label>{{ 'admin.schools.country' | translate }}
            <input formControlName="country" maxlength="100" />
          </label>
          <label>{{ 'admin.schools.contactEmail' | translate }}
            <input type="email" formControlName="contactEmail" maxlength="255" />
          </label>
          <label>{{ 'admin.schools.phone' | translate }}
            <input formControlName="phone" maxlength="40" />
          </label>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="form.invalid || busy()">{{ 'admin.schools.create' | translate }}</button>
          </div>
        </form>
      }

      <div class="toolbar">
        <input class="search" type="search" [value]="query()" (input)="onSearch($any($event.target).value)"
               [placeholder]="'admin.schools.searchPlaceholder' | translate" />
      </div>

      @if (loading()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      } @else if (schools().length === 0) {
        <p class="muted">{{ 'admin.schools.empty' | translate }}</p>
      } @else {
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>{{ 'admin.schools.name' | translate }}</th>
                <th>{{ 'admin.schools.code' | translate }}</th>
                <th>{{ 'admin.schools.license' | translate }}</th>
                <th>{{ 'admin.users.headerStatus' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (s of schools(); track s.id) {
                <tr>
                  <td>
                    <a [routerLink]="[s.id]"><strong>{{ s.name }}</strong></a>
                    @if (s.city || s.country) {
                      <small class="place">{{ place(s) }}</small>
                    }
                  </td>
                  <td><code>{{ s.code }}</code></td>
                  <td>
                    @if (s.currentLicense; as l) {
                      {{ 'admin.schools.seats' | translate: { count: l.seats } }}
                      <small class="place">{{ 'admin.schools.until' | translate: { date: (l.endsAt | localDate: 'long' : lang.current()) } }}</small>
                    } @else {
                      <span class="muted">{{ 'admin.schools.noLicense' | translate }}</span>
                    }
                  </td>
                  <td>
                    <span class="badge" [class.ok]="s.status === 'ACTIVE'" [class.ko]="s.status !== 'ACTIVE'">
                      {{ 'admin.schools.status.' + s.status | translate }}
                    </span>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <app-pager [page]="page()" [totalPages]="totalPages()" (pageChange)="load($event)" />
      }
    </section>
  `,
  styleUrl: './admin-shared.scss',
  styles: `
    .primary { padding: 0.5rem 0.9rem; border: none; border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font: inherit; font-weight: 600; cursor: pointer; }
    .primary:disabled { opacity: 0.5; cursor: not-allowed; }
    .create { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(240px, 100%), 1fr)); gap: 0.75rem 1rem; margin-bottom: 1.25rem; padding: 1rem; border: 1px solid var(--border); border-radius: 12px; background: var(--surface); }
    .create label { display: flex; flex-direction: column; gap: 0.3rem; font-size: 0.85rem; font-weight: 600; }
    .create input { padding: 0.5rem 0.65rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; font-weight: 400; }
    .create small { font-weight: 400; font-size: 0.75rem; }
    .form-actions { display: flex; align-items: flex-end; }
    .place { display: block; color: var(--muted); font-size: 0.78rem; }
    code { font-size: 0.85rem; }
  `,
})
export class AdminSchoolsComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  readonly lang = inject(LanguageService);

  readonly schools = signal<SchoolSummary[]>([]);
  readonly loading = signal(true);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly total = signal(0);
  readonly query = signal('');
  readonly creating = signal(false);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    code: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9]{2,10}$/)]],
    city: [''],
    country: [''],
    contactEmail: ['', Validators.email],
    phone: [''],
  });

  private readonly search$ = new Subject<string>();

  constructor() {
    this.search$.pipe(debounceTime(300), distinctUntilChanged()).subscribe(() => this.load(0));
  }

  ngOnInit(): void {
    this.load(0);
  }

  place(s: SchoolSummary): string {
    return [s.city, s.country].filter((part) => !!part).join(', ');
  }

  onSearch(value: string): void {
    this.query.set(value);
    this.search$.next(value);
  }

  load(page: number): void {
    this.loading.set(true);
    this.api.schools(this.query(), page, PAGE_SIZE).subscribe({
      next: (res) => {
        this.schools.set(res.content);
        this.page.set(res.page);
        this.totalPages.set(res.totalPages);
        this.total.set(res.totalElements);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  create(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.api.createSchool(this.form.getRawValue()).subscribe({
      next: (school) => {
        this.busy.set(false);
        this.router.navigate(['/admin/schools', school.id]);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.message.set(err.error?.message ?? this.translate.instant('admin.users.updateError'));
      },
    });
  }
}
