import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { GradeLevel } from '../../core/courses/course.models';
import { LanguageService } from '../../core/i18n/language.service';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { GradeLevelPipe } from '../../core/school/grade-level.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { LicensePlan } from '../../core/school/school.models';

/** Réglages des licences école : formules (places, durée, prix, proposée ou non) et niveaux scolaires. */
@Component({
  selector: 'app-admin-school-settings',
  imports: [TranslatePipe, MoneyPipe, GradeLevelPipe],
  template: `
    <section class="page">
      <div class="head">
        <div>
          <h1>{{ 'admin.nav.schoolSettings' | translate }}</h1>
          <p class="subtitle">{{ 'admin.schoolSettings.subtitle' | translate }}</p>
        </div>
      </div>

      @if (message(); as m) {
        <p class="flash" [class.ok-flash]="!m.error">{{ m.text }}</p>
      }

      <h2>{{ 'admin.schoolSettings.plans' | translate }}</h2>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>{{ 'admin.schools.plan' | translate }}</th>
              <th class="num">{{ 'admin.schools.seatsHeader' | translate }}</th>
              <th class="num">{{ 'admin.schools.durationDays' | translate }}</th>
              <th class="num">{{ 'admin.schools.price' | translate }} (€)</th>
              <th>{{ 'admin.schoolSettings.offered' | translate }}</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (p of plans(); track p.code) {
              <tr>
                <td>
                  <strong>{{ 'school.plans.' + p.code | translate }}</strong>
                  <small class="place">{{ p.price | money: 'EUR' : lang.current() }} · {{ 'admin.schools.seats' | translate: { count: p.seats } }}</small>
                </td>
                <td class="num"><input class="small" type="number" min="1" [value]="p.seats" #seats /></td>
                <td class="num"><input class="small" type="number" min="1" [value]="p.durationDays" #days /></td>
                <td class="num"><input class="small" type="number" min="0" step="0.01" [value]="p.price" [disabled]="p.trial" #price /></td>
                <td><input type="checkbox" [checked]="p.active" #active /></td>
                <td class="row-actions">
                  <button type="button" class="primary" [disabled]="busy()"
                          (click)="savePlan(p, seats.value, days.value, price.value, active.checked)">{{ 'common.save' | translate }}</button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>

      <h2>{{ 'admin.schoolSettings.levels' | translate }}</h2>
      <p class="muted hint">{{ 'admin.schoolSettings.levelsHint' | translate }}</p>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>{{ 'admin.schools.code' | translate }}</th>
              <th>{{ 'admin.schoolSettings.levelName' | translate }}</th>
              <th>{{ 'admin.schoolSettings.offered' | translate }}</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (level of levels(); track level.id) {
              <tr>
                <td><code>{{ level.code }}</code></td>
                <td>
                  <input class="name" [value]="level.name" maxlength="100" #name />
                  <small class="place">{{ level | gradeLevel }}</small>
                </td>
                <td><input type="checkbox" [checked]="level.active" #active /></td>
                <td class="row-actions">
                  <button type="button" class="primary" [disabled]="busy()" (click)="saveLevel(level, name.value, active.checked)">{{ 'common.save' | translate }}</button>
                </td>
              </tr>
            }
            <tr class="new-row">
              <td><input class="code" maxlength="20" [placeholder]="'admin.schoolSettings.codePlaceholder' | translate" (input)="0" #newCode /></td>
              <td><input class="name" maxlength="100" [placeholder]="'admin.schoolSettings.namePlaceholder' | translate" (input)="0" #newName /></td>
              <td></td>
              <td class="row-actions">
                <button type="button" class="primary" [disabled]="busy() || !newCode.value.trim() || !newName.value.trim()"
                        (click)="addLevel(newCode.value, newName.value); newCode.value = ''; newName.value = ''">+ {{ 'admin.schoolSettings.addLevel' | translate }}</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  `,
  styleUrl: './admin-shared.scss',
  styles: `
    h2 { margin: 1.5rem 0 0.6rem; font-size: 1.1rem; }
    .hint { margin: -0.3rem 0 0.6rem; font-size: 0.85rem; }
    .flash.ok-flash { border-color: #a7f3d0; background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .place { display: block; color: var(--muted); font-size: 0.78rem; }
    input.small { width: 6.5rem; }
    input.small, input.name, input.code { padding: 0.35rem 0.5rem; border: 1px solid var(--border); border-radius: 6px; font: inherit; }
    input.name { width: min(16rem, 100%); }
    input.code { width: 8rem; text-transform: uppercase; }
    button { padding: 0.45rem 0.8rem; border: 1px solid var(--accent, #2563eb); border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font: inherit; font-size: 0.85rem; font-weight: 600; cursor: pointer; white-space: nowrap; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
    .row-actions { text-align: right; }
  `,
})
export class AdminSchoolSettingsComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly translate = inject(TranslateService);
  readonly lang = inject(LanguageService);

  readonly plans = signal<LicensePlan[]>([]);
  readonly levels = signal<GradeLevel[]>([]);
  readonly busy = signal(false);
  readonly message = signal<{ text: string; error: boolean } | null>(null);

  ngOnInit(): void {
    this.api.adminPlans().subscribe((plans) => this.plans.set(plans));
    this.loadLevels();
  }

  savePlan(plan: LicensePlan, seats: string, days: string, price: string, active: boolean): void {
    this.busy.set(true);
    this.api
      .updatePlan(plan.code, {
        seats: Number(seats),
        durationDays: Number(days),
        price: plan.trial ? undefined : Number(price),
        active,
      })
      .subscribe({
        next: (saved) => {
          this.plans.update((list) => list.map((p) => (p.code === saved.code ? saved : p)));
          this.done();
        },
        error: (err: HttpErrorResponse) => this.fail(err),
      });
  }

  saveLevel(level: GradeLevel, name: string, active: boolean): void {
    this.busy.set(true);
    this.api.updateGradeLevel(level.id, { name: name.trim(), active }).subscribe({
      next: () => {
        this.loadLevels();
        this.done();
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  addLevel(code: string, name: string): void {
    this.busy.set(true);
    this.api.createGradeLevel(code.trim(), name.trim()).subscribe({
      next: () => {
        this.loadLevels();
        this.done();
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private loadLevels(): void {
    this.api.adminGradeLevels().subscribe((levels) => this.levels.set(levels));
  }

  private done(): void {
    this.busy.set(false);
    this.flash(this.translate.instant('admin.schools.saved'), false);
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(false);
    this.flash(err.error?.message ?? this.translate.instant('admin.users.updateError'), true);
  }

  private flash(text: string, error: boolean): void {
    this.message.set({ text, error });
    setTimeout(() => this.message.set(null), 4000);
  }
}
