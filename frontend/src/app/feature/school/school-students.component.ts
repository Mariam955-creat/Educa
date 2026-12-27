import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Subject, debounceTime, distinctUntilChanged, forkJoin } from 'rxjs';

import { CourseApiService } from '../../core/courses/course-api.service';
import { GradeLevel } from '../../core/courses/course.models';
import { LanguageService } from '../../core/i18n/language.service';
import { GradeLevelPipe } from '../../core/school/grade-level.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { MySchool, Student, StudentCourse, StudentCredential } from '../../core/school/school.models';
import { PagerComponent } from '../../shared/pager/pager.component';

const PAGE_SIZE = 50;
const CSV_TEMPLATE = 'Nom;Niveau;Matricule\nAwa Diop;6E;\nMoussa Ba;Terminale;2025001\n';

/**
 * Élèves de l'école : ajout un par un ou import CSV (tout ou rien), identifiants « CODE-MATRICULE » et mots de
 * passe provisoires montrés une seule fois (fiches PDF à imprimer), changement de niveau, réinitialisation du mot
 * de passe, archivage (libère une place de la licence).
 */
@Component({
  selector: 'app-school-students',
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe, GradeLevelPipe, PagerComponent],
  template: `
    <section class="page">
      <a class="back" routerLink="/my-school">‹ {{ 'school.my.nav' | translate }}</a>
      <header class="head">
        <h1>{{ 'school.students.title' | translate }}</h1>
        @if (school(); as s) {
          <span class="seats" [class.full]="freeSeats() <= 0">
            {{ 'school.students.seats' | translate: { used: s.usedSeats, total: s.school.currentLicense?.seats ?? 0 } }}
          </span>
        }
      </header>

      @if (school() && !school()!.school.currentLicense) {
        <p class="notice">{{ 'school.students.noLicense' | translate }} <a routerLink="/my-school">{{ 'school.my.chooseTitle' | translate }}</a></p>
      }
      @if (error(); as e) {
        <p class="notice" role="alert">{{ e }}</p>
      }

      @if (credentials().length > 0) {
        <div class="card credentials" role="region" [attr.aria-label]="'school.students.credentialsTitle' | translate">
          <h2>{{ 'school.students.credentialsTitle' | translate }}</h2>
          <p class="warn">{{ 'school.students.credentialsWarning' | translate }}</p>
          <div class="table-wrap">
            <table>
              <thead><tr>
                <th>{{ 'school.students.name' | translate }}</th>
                <th>{{ 'school.students.username' | translate }}</th>
                <th>{{ 'school.students.password' | translate }}</th>
              </tr></thead>
              <tbody>
                @for (c of credentials(); track c.student.id) {
                  <tr>
                    <td [attr.data-label]="'school.students.name' | translate">{{ c.student.fullName }}</td>
                    <td [attr.data-label]="'school.students.username' | translate"><code>{{ c.student.username }}</code></td>
                    <td [attr.data-label]="'school.students.password' | translate"><code>{{ c.password }}</code></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <div class="form-actions">
            <button type="button" class="primary" [disabled]="busy()" (click)="downloadPdf()">{{ 'school.students.downloadPdf' | translate }}</button>
            <button type="button" (click)="credentials.set([])">{{ 'school.students.closeCredentials' | translate }}</button>
          </div>
        </div>
      }

      <div class="columns">
        <form class="card" [formGroup]="form" (ngSubmit)="add()">
          <h2>{{ 'school.students.addTitle' | translate }}</h2>
          <div class="grid">
            <label>{{ 'school.students.name' | translate }} *<input formControlName="fullName" maxlength="150" /></label>
            <label>{{ 'school.students.level' | translate }} *
              <select formControlName="gradeLevelId">
                <option [ngValue]="null" disabled>—</option>
                @for (l of levels(); track l.id) {
                  <option [ngValue]="l.id">{{ l | gradeLevel }}</option>
                }
              </select>
            </label>
            <label>{{ 'school.students.matricule' | translate }}
              <input formControlName="matricule" maxlength="20" />
              <small>{{ 'school.students.matriculeHint' | translate }}</small>
            </label>
          </div>
          <div class="form-actions">
            <button type="submit" class="primary" [disabled]="form.invalid || busy() || freeSeats() <= 0">{{ 'school.students.add' | translate }}</button>
          </div>
        </form>

        <div class="card">
          <h2>{{ 'school.students.importTitle' | translate }}</h2>
          <p class="muted small">{{ 'school.students.importHelp' | translate }}</p>
          <pre class="sample">Nom;Niveau;Matricule
Awa Diop;6E;
Moussa Ba;Terminale;2025001</pre>
          <div class="form-actions">
            <input #file type="file" accept=".csv,text/csv,text/plain" [attr.aria-label]="'school.students.importTitle' | translate"
              (change)="importFile.set($any($event.target).files?.[0] ?? null)" />
          </div>
          <div class="form-actions">
            <button type="button" class="primary" [disabled]="!importFile() || busy()" (click)="importCsv(file)">{{ 'school.students.import' | translate }}</button>
            <button type="button" (click)="downloadTemplate()">{{ 'school.students.template' | translate }}</button>
          </div>
          @if (importErrors().length > 0) {
            <div class="import-errors" role="alert">
              <strong>{{ 'school.students.importFailed' | translate }}</strong>
              <ul>
                @for (e of importErrors(); track $index) {
                  <li>{{ e.line > 0 ? ('school.students.line' | translate: { line: e.line }) + ' — ' : '' }}{{ e.message }}</li>
                }
              </ul>
            </div>
          }
        </div>
      </div>

      <h2>{{ 'school.students.listTitle' | translate: { count: total() } }}</h2>
      <div class="filters">
        <input type="search" [value]="query()" (input)="onSearch($any($event.target).value)"
          [placeholder]="'school.students.search' | translate" [attr.aria-label]="'school.students.search' | translate" />
        <select [attr.aria-label]="'school.students.level' | translate" (change)="setLevel($any($event.target).value)">
          <option value="">{{ 'school.students.allLevels' | translate }}</option>
          @for (l of levels(); track l.id) {
            <option [value]="l.id">{{ l | gradeLevel }}</option>
          }
        </select>
        <select [attr.aria-label]="'admin.users.headerStatus' | translate" (change)="setStatus($any($event.target).value)">
          <option value="active">{{ 'school.students.activeOnly' | translate }}</option>
          <option value="archived">{{ 'school.students.archivedOnly' | translate }}</option>
          <option value="all">{{ 'school.students.all' | translate }}</option>
        </select>
      </div>

      @if (students().length === 0) {
        <p class="muted">{{ 'school.students.empty' | translate }}</p>
      } @else {
        <div class="table-wrap">
          <table>
            <thead><tr>
              <th>{{ 'school.students.name' | translate }}</th>
              <th>{{ 'school.students.username' | translate }}</th>
              <th>{{ 'school.students.level' | translate }}</th>
              <th>{{ 'admin.users.headerStatus' | translate }}</th>
              <th>{{ 'school.students.tracking' | translate }}</th>
              <th></th>
            </tr></thead>
            <tbody>
              @for (s of students(); track s.id) {
                <tr>
                  <td [attr.data-label]="'school.students.name' | translate">{{ s.fullName }}</td>
                  <td [attr.data-label]="'school.students.username' | translate"><code>{{ s.username }}</code></td>
                  <td [attr.data-label]="'school.students.level' | translate">
                    <select [attr.aria-label]="'school.students.level' | translate" [disabled]="busy() || !s.active"
                      (change)="changeLevel(s, +$any($event.target).value)">
                      @for (l of levels(); track l.id) {
                        <option [value]="l.id" [selected]="l.id === s.gradeLevel?.id">{{ l | gradeLevel }}</option>
                      }
                    </select>
                  </td>
                  <td [attr.data-label]="'admin.users.headerStatus' | translate">
                    @if (s.suspended) {
                      <span class="badge blocked" [attr.title]="s.suspensionReason">⛔ {{ 'school.students.blocked' | translate }}</span>
                      @if (s.suspensionReason) {
                        <small class="reason">{{ s.suspensionReason }}</small>
                      }
                    } @else {
                      <span class="badge" [class.ko]="!s.active">{{ (s.active ? 'school.students.active' : 'school.students.archived') | translate }}</span>
                    }
                    @if (s.active && s.passwordPending) {
                      <span class="badge pending">{{ 'school.students.pending' | translate }}</span>
                    }
                  </td>
                  <td [attr.data-label]="'school.students.tracking' | translate">
                    <button type="button" class="link" (click)="toggleCourses(s)" [attr.aria-expanded]="openId() === s.id">
                      {{ 'school.students.trackingLine' | translate: { courses: s.courses, progress: s.averageProgress, certificates: s.certificates } }}
                    </button>
                  </td>
                  <td class="row-actions">
                    @if (s.active) {
                      <button type="button" [disabled]="busy()" (click)="reset(s)">{{ 'school.students.resetPassword' | translate }}</button>
                      <button type="button" [class.warn]="!s.suspended" [disabled]="busy()" (click)="toggleBlock(s)">
                        {{ (s.suspended ? 'school.students.unblock' : 'school.students.block') | translate }}
                      </button>
                    }
                    <button type="button" [disabled]="busy()" (click)="toggle(s)">
                      {{ (s.active ? 'school.students.archive' : 'school.students.reactivate') | translate }}
                    </button>
                  </td>
                </tr>
                @if (openId() === s.id) {
                  <tr class="detail">
                    <td colspan="6">
                      @if (studentCourses() === null) {
                        <span class="muted">{{ 'common.loading' | translate }}</span>
                      } @else if (studentCourses()!.length === 0) {
                        <span class="muted">{{ 'school.students.noCourses' | translate }}</span>
                      } @else {
                        <ul class="courses">
                          @for (c of studentCourses(); track c.courseId) {
                            <li>
                              <span>{{ c.title }}</span>
                              <span class="bar"><span class="fill" [style.width.%]="c.progressPercent"></span></span>
                              <span class="muted">{{ c.progressPercent }} %@if (c.certified) { · 🎓 }</span>
                            </li>
                          }
                        </ul>
                      }
                    </td>
                  </tr>
                }
              }
            </tbody>
          </table>
        </div>
        <app-pager [page]="page()" [totalPages]="totalPages()" (pageChange)="load($event)" />
      }
    </section>
  `,
  styleUrl: './school-pages.scss',
  styles: `
    .back { display: inline-block; margin-bottom: 0.75rem; font-size: 0.85rem; text-decoration: none; }
    .head { display: flex; flex-wrap: wrap; align-items: center; gap: 0.75rem; justify-content: space-between; }
    .head h1 { margin: 0; }
    .seats { font-weight: 600; color: var(--success-strong, #047857); }
    .seats.full { color: var(--danger, #b91c1c); }
    .columns { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(380px, 100%), 1fr)); gap: 1rem; margin-top: 1rem; }
    .columns h2, .credentials h2 { margin-top: 0; }
    .grid select, .filters select, .filters input, td select { padding: 0.5rem 0.6rem; border: 1px solid var(--border, #dbe3ef); border-radius: 8px; }
    .credentials { margin-top: 1rem; border: 2px solid var(--accent, #2563eb); }
    .link { padding: 0; border: 0; background: none; color: var(--accent, #2563eb); font-size: 0.85rem; cursor: pointer; text-align: start; }
    .courses { display: flex; flex-direction: column; gap: 0.4rem; margin: 0; padding: 0; list-style: none; font-size: 0.85rem; }
    .courses li { display: grid; grid-template-columns: minmax(0, 2fr) minmax(60px, 1fr) auto; gap: 0.75rem; align-items: center; }
    .bar { height: 6px; overflow: hidden; border-radius: 999px; background: var(--border, #dbe3ef); }
    .fill { display: block; height: 100%; background: var(--accent, #2563eb); }
    .warn { color: #92400e; font-weight: 600; }
    code { font-size: 0.95rem; }
    .sample { margin: 0.5rem 0; padding: 0.6rem 0.8rem; border-radius: 8px; background: var(--bg, #eff6ff); font-size: 0.85rem; }
    .small { font-size: 0.85rem; }
    .import-errors { margin-top: 0.75rem; color: var(--danger, #b91c1c); font-size: 0.88rem; }
    .import-errors ul { margin: 0.3rem 0 0; padding-left: 1.2rem; }
    .filters { display: flex; flex-wrap: wrap; gap: 0.5rem; margin-bottom: 0.75rem; }
    .filters input { flex: 1 1 14rem; }
    .badge.pending { margin-left: 0.3rem; background: var(--warning-soft, #fef3c7); color: #92400e; }
    .badge.blocked { background: #fee2e2; color: var(--danger, #b91c1c); }
    .reason { display: block; margin-top: 0.2rem; color: var(--muted, #6b7280); font-size: 0.8rem; }
    .row-actions button.warn { color: var(--danger, #b91c1c); border-color: var(--danger, #b91c1c); }
    .row-actions { display: flex; gap: 0.4rem; justify-content: flex-end; flex-wrap: wrap; }
    .row-actions button { padding: 0.35rem 0.6rem; font-size: 0.82rem; }
  `,
})
export class SchoolStudentsComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly courses = inject(CourseApiService);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);
  private readonly lang = inject(LanguageService);

  readonly school = signal<MySchool | null>(null);
  readonly levels = signal<GradeLevel[]>([]);
  readonly students = signal<Student[]>([]);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly total = signal(0);
  readonly query = signal('');
  readonly levelFilter = signal<number | null>(null);
  readonly statusFilter = signal<boolean | null>(true);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly credentials = signal<StudentCredential[]>([]);
  readonly importFile = signal<File | null>(null);
  readonly importErrors = signal<{ line: number; message: string }[]>([]);
  /** Élève dont on affiche les cours (une ligne dépliée à la fois). */
  readonly openId = signal<number | null>(null);
  readonly studentCourses = signal<StudentCourse[] | null>(null);

  readonly freeSeats = computed(() => {
    const s = this.school();
    return s ? (s.school.currentLicense?.seats ?? 0) - s.usedSeats : 0;
  });

  readonly form = this.fb.group({
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    gradeLevelId: [null as number | null, Validators.required],
    matricule: ['', Validators.pattern(/^[A-Za-z0-9]{0,20}$/)],
  });

  private readonly search$ = new Subject<string>();

  ngOnInit(): void {
    this.search$.pipe(debounceTime(300), distinctUntilChanged()).subscribe(() => this.load(0));
    forkJoin([this.courses.gradeLevels(), this.api.mySchool()]).subscribe({
      next: ([levels, school]) => {
        this.levels.set(levels);
        this.school.set(school);
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
    this.load(0);
  }

  load(page: number): void {
    this.api
      .students({ q: this.query().trim() || undefined, gradeLevelId: this.levelFilter(), active: this.statusFilter() }, page, PAGE_SIZE)
      .subscribe({
        next: (res) => {
          this.students.set(res.content);
          this.page.set(res.page);
          this.totalPages.set(res.totalPages);
          this.total.set(res.totalElements);
        },
        error: (err: HttpErrorResponse) => this.fail(err),
      });
  }

  onSearch(value: string): void {
    this.query.set(value);
    this.search$.next(value);
  }

  setLevel(value: string): void {
    this.levelFilter.set(value ? +value : null);
    this.load(0);
  }

  setStatus(value: string): void {
    this.statusFilter.set(value === 'all' ? null : value === 'active');
    this.load(0);
  }

  add(): void {
    const { fullName, gradeLevelId, matricule } = this.form.getRawValue();
    this.run(
      this.api.createStudent({ fullName: fullName!.trim(), gradeLevelId: gradeLevelId!, matricule: matricule?.trim() || undefined }),
      (created) => {
        this.credentials.update((list) => [created, ...list]);
        this.form.reset({ fullName: '', gradeLevelId, matricule: '' });
      },
    );
  }

  importCsv(input: HTMLInputElement): void {
    const file = this.importFile();
    if (!file) return;
    this.importErrors.set([]);
    this.run(this.api.importStudents(file), (result) => {
      if (result.errors.length > 0) {
        this.importErrors.set(result.errors);
        return;
      }
      this.credentials.update((list) => [...result.created, ...list]);
      this.importFile.set(null);
      input.value = '';
    });
  }

  toggleCourses(s: Student): void {
    if (this.openId() === s.id) {
      this.openId.set(null);
      return;
    }
    this.openId.set(s.id);
    this.studentCourses.set(null);
    this.api.studentCourses(s.id).subscribe({ next: (c) => this.studentCourses.set(c), error: () => this.studentCourses.set([]) });
  }

  changeLevel(s: Student, gradeLevelId: number): void {
    this.run(this.api.updateStudent(s.id, { gradeLevelId }), () => undefined);
  }

  toggle(s: Student): void {
    const key = s.active ? 'school.students.confirmArchive' : 'school.students.confirmReactivate';
    if (!confirm(this.translate.instant(key, { name: s.fullName }))) return;
    this.run(this.api.updateStudent(s.id, { active: !s.active }), () => undefined);
  }

  /** Bloquer (motif facultatif, visible seulement par l'école) ou débloquer un élève. */
  toggleBlock(s: Student): void {
    if (s.suspended) {
      if (!confirm(this.translate.instant('school.students.confirmUnblock', { name: s.fullName }))) return;
      this.run(this.api.updateStudent(s.id, { suspended: false }), () => undefined);
      return;
    }
    const reason = prompt(this.translate.instant('school.students.blockPrompt', { name: s.fullName }), '');
    if (reason === null) return;
    this.run(this.api.updateStudent(s.id, { suspended: true, suspensionReason: reason.trim().slice(0, 300) }), () => undefined);
  }

  reset(s: Student): void {
    if (!confirm(this.translate.instant('school.students.confirmReset', { name: s.fullName }))) return;
    this.run(this.api.resetStudentPassword(s.id), (c) =>
      this.credentials.update((list) => [c, ...list.filter((x) => x.student.id !== c.student.id)]),
    );
  }

  downloadPdf(): void {
    this.busy.set(true);
    this.api.credentialsPdf(this.credentials(), this.lang.current()).subscribe({
      next: (blob) => {
        this.busy.set(false);
        this.save(blob, 'identifiants-eleves.pdf');
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  downloadTemplate(): void {
    // BOM : Excel ouvre ainsi le fichier en UTF-8 (accents des noms)
    this.save(new Blob(['\uFEFF' + CSV_TEMPLATE], { type: 'text/csv;charset=utf-8' }), 'modele-eleves.csv');
  }

  /** Lance une action, puis recharge la liste et le compteur de places. */
  private run<T>(request: import('rxjs').Observable<T>, done: (value: T) => void): void {
    this.busy.set(true);
    this.error.set(null);
    request.subscribe({
      next: (value) => {
        this.busy.set(false);
        done(value);
        this.load(this.page());
        this.api.mySchool().subscribe((s) => this.school.set(s));
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private save(blob: Blob, name: string): void {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = name;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(false);
    this.error.set(err.error?.message ?? this.translate.instant('school.my.error'));
  }
}
