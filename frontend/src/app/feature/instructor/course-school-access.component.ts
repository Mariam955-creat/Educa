import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';

import { CourseApiService } from '../../core/courses/course-api.service';
import { CourseSchoolAccess, GradeLevel } from '../../core/courses/course.models';
import { GradeLevelPipe } from '../../core/school/grade-level.pipe';

/**
 * Ouverture du cours aux licences école (éditeur de cours) : le formateur coche « éligible » et propose les niveaux
 * scolaires ; l'administration confirme. Une modification après confirmation repasse en attente.
 */
@Component({
  selector: 'app-course-school-access',
  imports: [TranslatePipe, GradeLevelPipe],
  template: `
    <div class="card">
      <label class="eligible">
        <input type="checkbox" [checked]="eligible()" (change)="eligible.set($any($event.target).checked)" />
        <span>
          <strong>{{ 'courseEditor.school.eligible' | translate }}</strong>
          <small class="muted">{{ 'courseEditor.school.eligibleHint' | translate }}</small>
        </span>
      </label>

      @if (eligible()) {
        <p class="label">{{ 'courseEditor.school.levels' | translate }}</p>
        <div class="levels">
          @for (level of levels(); track level.id) {
            <label class="chip" [class.on]="selected().has(level.id)">
              <input type="checkbox" [checked]="selected().has(level.id)" (change)="toggle(level.id)" />
              {{ level | gradeLevel }}
            </label>
          }
        </div>
      }

      <div class="footer">
        @if (saved(); as s) {
          @if (s.schoolEligible) {
            <span class="state" [class.ok]="s.confirmed">
              {{ (s.confirmed ? 'courseEditor.school.confirmed' : 'courseEditor.school.pending') | translate }}
            </span>
          }
        }
        @if (error()) {
          <span class="error">{{ error() }}</span>
        }
        <button type="button" [disabled]="!dirty() || !valid() || busy()" (click)="save()">{{ 'common.save' | translate }}</button>
      </div>
    </div>
  `,
  styles: `
    .card { display: flex; flex-direction: column; gap: 0.75rem; padding: 1rem; border: 1px solid var(--border); border-radius: 12px; background: var(--surface); }
    .eligible { display: flex; gap: 0.6rem; align-items: flex-start; cursor: pointer; }
    .eligible input { margin-top: 0.25rem; }
    .eligible span { display: flex; flex-direction: column; gap: 0.15rem; }
    .eligible small { font-size: 0.82rem; }
    .label { margin: 0; font-size: 0.85rem; font-weight: 600; }
    .levels { display: flex; flex-wrap: wrap; gap: 0.4rem; }
    .chip { display: inline-flex; align-items: center; gap: 0.35rem; padding: 0.3rem 0.7rem; border: 1px solid var(--border); border-radius: 999px; font-size: 0.85rem; cursor: pointer; }
    .chip.on { border-color: var(--accent, #2563eb); background: var(--accent-soft, #eff6ff); color: var(--accent, #2563eb); font-weight: 600; }
    .chip input { margin: 0; }
    .footer { display: flex; flex-wrap: wrap; align-items: center; justify-content: flex-end; gap: 0.75rem; }
    .state { margin-right: auto; padding: 0.2rem 0.6rem; border-radius: 999px; background: #fef3c7; color: #92400e; font-size: 0.8rem; font-weight: 600; }
    .state.ok { background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .error { color: var(--danger, #b91c1c); font-size: 0.85rem; }
    button { padding: 0.5rem 0.9rem; border: none; border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font: inherit; font-weight: 600; cursor: pointer; }
    button:disabled { opacity: 0.5; cursor: not-allowed; }
  `,
})
export class CourseSchoolAccessComponent implements OnInit {
  private readonly api = inject(CourseApiService);
  private readonly translate = inject(TranslateService);

  readonly courseId = input.required<number>();

  readonly levels = signal<GradeLevel[]>([]);
  readonly saved = signal<CourseSchoolAccess | null>(null);
  readonly eligible = signal(false);
  readonly selected = signal<Set<number>>(new Set());
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  readonly valid = computed(() => !this.eligible() || this.selected().size > 0);
  readonly dirty = computed(() => {
    const s = this.saved();
    if (!s) return false;
    const before = new Set(s.gradeLevels.map((l) => l.id));
    const now = this.eligible() ? this.selected() : new Set<number>();
    return s.schoolEligible !== this.eligible() || before.size !== now.size || [...now].some((id) => !before.has(id));
  });

  ngOnInit(): void {
    forkJoin([this.api.gradeLevels(), this.api.schoolAccess(this.courseId())]).subscribe(([levels, access]) => {
      this.levels.set(levels);
      this.show(access);
    });
  }

  toggle(id: number): void {
    const next = new Set(this.selected());
    if (next.has(id)) next.delete(id);
    else next.add(id);
    this.selected.set(next);
  }

  save(): void {
    this.busy.set(true);
    this.error.set(null);
    const ids = this.eligible() ? [...this.selected()] : [];
    this.api.updateSchoolAccess(this.courseId(), this.eligible(), ids).subscribe({
      next: (access) => {
        this.busy.set(false);
        this.show(access);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.error.set(err.error?.message ?? this.translate.instant('admin.users.updateError'));
      },
    });
  }

  private show(access: CourseSchoolAccess): void {
    this.saved.set(access);
    this.eligible.set(access.schoolEligible);
    this.selected.set(new Set(access.gradeLevels.map((l) => l.id)));
    // Un niveau désactivé depuis reste affiché tant qu'il est rattaché au cours
    const known = new Set(this.levels().map((l) => l.id));
    const missing = access.gradeLevels.filter((l) => !known.has(l.id));
    if (missing.length) this.levels.update((list) => [...list, ...missing]);
  }
}
