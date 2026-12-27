import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { AdminLicense, LicensePhase, LicenseRegistrySummary, LicenseTransfer } from '../../core/school/school.models';
import { PagerComponent } from '../../shared/pager/pager.component';

/**
 * Registre des licences école : en cours, bientôt terminées, programmées, non renouvelées (écoles qui ont perdu
 * l'accès) — pour relancer les écoles et suivre les places vendues.
 */
@Component({
  selector: 'app-admin-licenses',
  imports: [RouterLink, TranslatePipe, LocalDatePipe, MoneyPipe, PagerComponent],
  template: `
    <section class="page">
      <h1>{{ 'admin.licenses.title' | translate }}</h1>
      <p class="muted">{{ 'admin.licenses.intro' | translate }}</p>

      @if (transfers().length > 0) {
        <div class="transfers">
          <h2>🔁 {{ 'admin.licenses.transfers.title' | translate: { count: transfers().length } }}</h2>
          @for (t of transfers(); track t.id) {
            <div class="transfer">
              <div>
                <strong>{{ t.fromSchoolName }}</strong> <code>{{ t.fromSchoolCode }}</code> → <strong>{{ t.toSchoolName }}</strong> <code>{{ t.toSchoolCode }}</code>
                <small>{{ 'admin.licenses.transfers.detail' | translate: { seats: t.seats, end: (t.licenseEndsAt | localDate: 'short' : lang.current()) } }}</small>
                @if (t.reason) { <small>« {{ t.reason }} »</small> }
              </div>
              <div class="actions">
                <button type="button" class="ok" [disabled]="busy()" (click)="approve(t)">{{ 'admin.licenses.transfers.approve' | translate }}</button>
                <button type="button" class="ko" [disabled]="busy()" (click)="reject(t)">{{ 'admin.licenses.transfers.reject' | translate }}</button>
              </div>
            </div>
          }
          @if (transferError(); as e) { <p class="error" role="alert">{{ e }}</p> }
        </div>
      }

      @if (summary(); as s) {
        <div class="kpis">
          <button type="button" class="kpi" [class.on]="phase() === 'CURRENT'" (click)="setPhase('CURRENT')">
            <strong>{{ s.schoolsWithLicense }}</strong><span>{{ 'admin.licenses.kpi.schools' | translate }}</span>
          </button>
          <button type="button" class="kpi warn" [class.on]="phase() === 'EXPIRING'" (click)="setPhase('EXPIRING')">
            <strong>{{ s.expiringSoon }}</strong><span>{{ 'admin.licenses.kpi.expiring' | translate }}</span>
          </button>
          <button type="button" class="kpi danger" [class.on]="phase() === 'LAPSED'" (click)="setPhase('LAPSED')">
            <strong>{{ s.lapsedSchools }}</strong><span>{{ 'admin.licenses.kpi.lapsed' | translate }}</span>
          </button>
          <div class="kpi static">
            <strong>{{ s.seatsUsed }} / {{ s.seatsSold }}</strong><span>{{ 'admin.licenses.kpi.seats' | translate }}</span>
          </div>
          <div class="kpi static">
            <strong>{{ s.revenue12Months | money: 'EUR' : lang.current() }}</strong><span>{{ 'admin.licenses.kpi.revenue' | translate }}</span>
          </div>
        </div>
      }

      <div class="filters">
        <div class="tabs" role="tablist">
          @for (p of phases; track p) {
            <button type="button" role="tab" [class.on]="phase() === p" [attr.aria-selected]="phase() === p" (click)="setPhase(p)">
              {{ 'admin.licenses.phase.' + (p ?? 'ALL') | translate }}
            </button>
          }
        </div>
        <input type="search" [placeholder]="'admin.licenses.search' | translate" (input)="search$.next($any($event.target).value)" />
      </div>

      @if (rows() === null) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      } @else if (rows()!.length === 0) {
        <p class="muted empty">{{ 'admin.licenses.empty' | translate }}</p>
      } @else {
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>{{ 'admin.licenses.school' | translate }}</th>
                <th>{{ 'admin.licenses.plan' | translate }}</th>
                <th>{{ 'admin.licenses.seats' | translate }}</th>
                <th>{{ 'admin.licenses.period' | translate }}</th>
                <th>{{ 'admin.licenses.status' | translate }}</th>
                <th>{{ 'admin.licenses.source' | translate }}</th>
              </tr>
            </thead>
            <tbody>
              @for (l of rows(); track l.id) {
                <tr>
                  <td [attr.data-label]="'admin.licenses.school' | translate">
                    <a [routerLink]="['/admin/schools', l.schoolId]">{{ l.schoolName }}</a> <code>{{ l.schoolCode }}</code>
                  </td>
                  <td [attr.data-label]="'admin.licenses.plan' | translate">{{ l.planCode ? ('school.plans.' + l.planCode | translate) : ('admin.licenses.custom' | translate) }}</td>
                  <td [attr.data-label]="'admin.licenses.seats' | translate">
                    @if (l.phase === 'CURRENT' || l.phase === 'EXPIRING') {
                      {{ l.usedSeats }} / {{ l.seats }}
                    } @else {
                      {{ l.seats }}
                    }
                  </td>
                  <td [attr.data-label]="'admin.licenses.period' | translate">
                    {{ l.startsAt | localDate: 'short' : lang.current() }} → {{ l.endsAt | localDate: 'short' : lang.current() }}
                  </td>
                  <td [attr.data-label]="'admin.licenses.status' | translate">
                    <span class="pill" [class]="'pill ' + l.phase">{{ 'admin.licenses.phase.' + l.phase | translate }}</span>
                    @if (l.phase === 'CURRENT' || l.phase === 'EXPIRING') {
                      <small>{{ 'admin.licenses.daysLeft' | translate: { days: l.daysLeft } }}</small>
                    } @else if (l.phase === 'LAPSED') {
                      <small>{{ 'admin.licenses.daysAgo' | translate: { days: -l.daysLeft } }}</small>
                    }
                  </td>
                  <td [attr.data-label]="'admin.licenses.source' | translate">
                    {{ 'admin.licenses.sources.' + l.source | translate }}
                    @if (l.price > 0) { · {{ l.price | money: 'EUR' : lang.current() }} }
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
  styles: `
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: 0.75rem; margin: 1rem 0; }
    .kpi { display: grid; gap: 0.2rem; padding: 0.9rem 1rem; text-align: left; border: 1px solid var(--border, #e5e7eb);
      border-left: 4px solid var(--accent, #2563eb); border-radius: 12px; background: var(--surface, #fff); font: inherit; color: inherit; cursor: pointer;
      strong { font-size: 1.4rem; } span { color: var(--muted, #6b7280); font-size: 0.85rem; }
      &.warn { border-left-color: var(--warning, #f59e0b); } &.danger { border-left-color: var(--danger, #b91c1c); }
      &.static { cursor: default; border-left-color: var(--success, #10b981); }
      &.on { box-shadow: 0 0 0 2px var(--accent, #2563eb); } }
    .filters { display: flex; flex-wrap: wrap; gap: 0.75rem; align-items: center; justify-content: space-between; margin-bottom: 0.75rem;
      input { padding: 0.5rem 0.7rem; border: 1px solid var(--border, #d1d5db); border-radius: 8px; min-width: 14rem; font: inherit; } }
    .tabs { display: flex; flex-wrap: wrap; gap: 0.3rem;
      button { padding: 0.4rem 0.8rem; border: 1px solid var(--border, #d1d5db); border-radius: 999px; background: #fff; font: inherit; font-size: 0.85rem; }
      button.on { background: var(--accent, #2563eb); border-color: var(--accent, #2563eb); color: #fff; } }
    .pill { display: inline-block; padding: 0.15rem 0.55rem; border-radius: 999px; font-size: 0.78rem; font-weight: 700; background: #e5e7eb; }
    .pill.CURRENT { background: #d1fae5; color: #047857; } .pill.EXPIRING { background: #fef3c7; color: #92400e; }
    .pill.LAPSED, .pill.SUSPENDED { background: #fee2e2; color: #b91c1c; } .pill.UPCOMING { background: #dbeafe; color: #1d4ed8; }
    small { display: block; color: var(--muted, #6b7280); margin-top: 0.15rem; }
    code { font-size: 0.8rem; color: var(--muted, #6b7280); }
    .empty { padding: 1.5rem; text-align: center; }
    .transfers { margin: 1rem 0; padding: 1rem; border: 1px solid #fcd34d; border-radius: 12px; background: #fffbeb;
      h2 { margin: 0 0 0.5rem; font-size: 1.05rem; } }
    .transfer { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 0.75rem; padding: 0.6rem 0; border-top: 1px solid #fde68a; }
    .actions { display: flex; gap: 0.5rem; align-items: center;
      button { padding: 0.45rem 0.9rem; border-radius: 8px; font: inherit; font-weight: 700; }
      .ok { border: 0; background: var(--success, #10b981); color: #fff; }
      .ko { border: 1px solid var(--danger, #b91c1c); background: #fff; color: var(--danger, #b91c1c); } }
    .error { color: var(--danger, #b91c1c); }
  `,
})
export class AdminLicensesComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  readonly lang = inject(LanguageService);
  private readonly translate = inject(TranslateService);
  readonly transfers = signal<LicenseTransfer[]>([]);
  readonly transferError = signal<string | null>(null);
  readonly busy = signal(false);

  readonly phases: (LicensePhase | null)[] = [null, 'CURRENT', 'EXPIRING', 'UPCOMING', 'LAPSED', 'RENEWED', 'SUSPENDED'];
  readonly phase = signal<LicensePhase | null>(null);
  readonly rows = signal<AdminLicense[] | null>(null);
  readonly summary = signal<LicenseRegistrySummary | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly search$ = new Subject<string>();
  private query = '';

  ngOnInit(): void {
    this.refreshTop();
    this.search$.pipe(debounceTime(300), distinctUntilChanged()).subscribe((q) => {
      this.query = q;
      this.load(0);
    });
    this.load(0);
  }

  /** Demandes de transfert en attente et indicateurs. */
  private refreshTop(): void {
    this.api.licenseSummary().subscribe({ next: (s) => this.summary.set(s) });
    this.api.licenseTransfers('PENDING').subscribe({ next: (t) => this.transfers.set(t) });
  }

  approve(t: LicenseTransfer): void {
    if (!confirm(this.translate.instant('admin.licenses.transfers.confirmApprove', { from: t.fromSchoolName, to: t.toSchoolName }))) return;
    this.decide(this.api.approveLicenseTransfer(t.id));
  }

  reject(t: LicenseTransfer): void {
    const reason = prompt(this.translate.instant('admin.licenses.transfers.rejectPrompt', { from: t.fromSchoolName }), '');
    if (reason === null) return;
    this.decide(this.api.rejectLicenseTransfer(t.id, reason.trim()));
  }

  private decide(request: ReturnType<SchoolApiService['approveLicenseTransfer']>): void {
    this.busy.set(true);
    this.transferError.set(null);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.refreshTop();
        this.load(this.page());
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.transferError.set(err.error?.message ?? null);
      },
    });
  }

  setPhase(phase: LicensePhase | null): void {
    this.phase.set(this.phase() === phase && phase !== null ? null : phase);
    this.load(0);
  }

  load(page: number): void {
    this.rows.set(null);
    this.api.licenses(this.phase(), this.query, page).subscribe({
      next: (res) => {
        this.rows.set(res.content);
        this.page.set(res.page);
        this.totalPages.set(res.totalPages);
      },
      error: () => this.rows.set([]),
    });
  }
}
