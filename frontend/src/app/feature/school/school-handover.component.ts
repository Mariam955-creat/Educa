import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, input, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { LicenseTransfer } from '../../core/school/school.models';

/**
 * « Mon école » : transmettre la gestion à une autre personne (avant de supprimer son compte, par exemple) ou, si
 * l'école arrête, demander le transfert de sa licence en cours à une autre école (validé par l'administration).
 */
@Component({
  selector: 'app-school-handover',
  imports: [ReactiveFormsModule, TranslatePipe, LocalDatePipe],
  template: `
    <h2>{{ 'school.handover.title' | translate }}</h2>
    <div class="cards">
      <form class="card" [formGroup]="handover" (ngSubmit)="submitHandover()">
        <h3>👤 {{ 'school.handover.manager' | translate }}</h3>
        <p class="muted">{{ 'school.handover.managerHint' | translate }}</p>
        <label>{{ 'school.handover.email' | translate }}<input type="email" formControlName="email" maxlength="255" /></label>
        <label>{{ 'school.handover.password' | translate }}<input type="password" formControlName="password" autocomplete="current-password" /></label>
        <button type="submit" class="primary" [disabled]="handover.invalid || busy()">{{ 'school.handover.submit' | translate }}</button>
      </form>

      <div class="card">
        <h3>🔁 {{ 'school.transfer.title' | translate }}</h3>
        <p class="muted">{{ 'school.transfer.hint' | translate }}</p>
        @if (transfer(); as t) {
          <div class="status" [class]="'status ' + t.status">
            <strong>{{ 'school.transfer.status.' + t.status | translate: { school: t.toSchoolName } }}</strong>
            <small>{{ t.createdAt | localDate: 'short' : lang.current() }} · {{ t.toSchoolName }} ({{ t.toSchoolCode }})</small>
            @if (t.adminReason) { <small>{{ 'school.transfer.adminReason' | translate }} : {{ t.adminReason }}</small> }
            @if (t.status === 'PENDING') {
              <button type="button" class="link" [disabled]="busy()" (click)="cancel()">{{ 'school.transfer.cancel' | translate }}</button>
            }
          </div>
        }
        @if (transfer()?.status !== 'PENDING') {
          @if (hasLicense()) {
            <form [formGroup]="transferForm" (ngSubmit)="submitTransfer()">
              <label>{{ 'school.transfer.target' | translate }}<input formControlName="targetCode" maxlength="20" placeholder="LUMIERE" /></label>
              <label>{{ 'school.transfer.reason' | translate }}<textarea formControlName="reason" rows="2" maxlength="500"></textarea></label>
              <button type="submit" class="danger" [disabled]="transferForm.invalid || busy()">{{ 'school.transfer.submit' | translate }}</button>
            </form>
          } @else {
            <p class="muted">{{ 'school.transfer.noLicense' | translate }}</p>
          }
        }
      </div>
    </div>
    @if (message(); as msg) { <p class="ok" role="status">{{ msg }}</p> }
    @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
  `,
  styles: `
    .cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr)); gap: 1rem; }
    .card { display: grid; gap: 0.6rem; align-content: start; }
    form { display: grid; gap: 0.6rem; }
    h3 { margin: 0; font-size: 1.05rem; }
    p { margin: 0; font-size: 0.9rem; }
    label { display: grid; gap: 0.3rem; font-weight: 600; font-size: 0.9rem; }
    input, textarea { padding: 0.5rem 0.7rem; border: 1px solid var(--border, #d1d5db); border-radius: 8px; font: inherit; font-weight: 400; }
    button.danger { padding: 0.55rem 1rem; border: 1px solid var(--danger, #b91c1c); border-radius: 8px; background: #fff;
      color: var(--danger, #b91c1c); font: inherit; font-weight: 700; justify-self: start; }
    button.primary { justify-self: start; }
    .link { border: 0; background: none; padding: 0; color: var(--danger, #b91c1c); font: inherit; font-weight: 600; justify-self: start; cursor: pointer; }
    .status { display: grid; gap: 0.2rem; padding: 0.7rem 0.85rem; border-radius: 10px; background: var(--bg, #f1f5f9); }
    .status.PENDING { background: #fef3c7; } .status.APPROVED { background: #d1fae5; } .status.REJECTED { background: #fee2e2; }
    small { color: var(--muted, #6b7280); }
    .ok { color: var(--success-text, #047857); } .error { color: var(--danger, #b91c1c); }
  `,
})
export class SchoolHandoverComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  readonly lang = inject(LanguageService);

  /** L'école a une licence en cours (sinon rien à transférer). */
  readonly hasLicense = input(false);
  /** Une décision a changé l'école : la page recharge ses données. */
  readonly changed = output<void>();

  readonly transfer = signal<LicenseTransfer | null>(null);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);

  readonly handover = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  readonly transferForm = this.fb.nonNullable.group({
    targetCode: ['', [Validators.required, Validators.maxLength(20)]],
    reason: ['', Validators.maxLength(500)],
  });

  ngOnInit(): void {
    this.api.myLicenseTransfer().subscribe({ next: (t) => this.transfer.set(t ?? null) });
  }

  submitHandover(): void {
    const { email, password } = this.handover.getRawValue();
    if (!confirm(this.translate.instant('school.handover.confirm', { email }))) return;
    this.start();
    this.api.handOver(email.trim(), password).subscribe({
      // Plus gestionnaire : le nouveau jeton n'a plus le rôle, retour à l'espace personnel
      next: () => this.auth.refresh().subscribe({ complete: () => void this.router.navigateByUrl('/account') }),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  submitTransfer(): void {
    const { targetCode, reason } = this.transferForm.getRawValue();
    if (!confirm(this.translate.instant('school.transfer.confirm', { code: targetCode.trim().toUpperCase() }))) return;
    this.start();
    this.api.requestLicenseTransfer(targetCode.trim(), reason.trim()).subscribe({
      next: (t) => {
        this.busy.set(false);
        this.transfer.set(t);
        this.transferForm.reset();
        this.message.set(this.translate.instant('school.transfer.sent'));
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  cancel(): void {
    this.start();
    this.api.cancelLicenseTransfer().subscribe({
      next: () => {
        this.busy.set(false);
        this.transfer.update((t) => (t ? { ...t, status: 'CANCELLED' } : t));
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private start(): void {
    this.busy.set(true);
    this.message.set(null);
    this.error.set(null);
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(false);
    this.error.set(err.error?.message ?? this.translate.instant('school.my.error'));
  }
}
