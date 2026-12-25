import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { GradeLevelPipe } from '../../core/school/grade-level.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { SchoolDashboard } from '../../core/school/school.models';

/** Tableau de bord de l'école (gestionnaire) : élèves, inscriptions, progression et certificats. */
@Component({
  selector: 'app-school-dashboard',
  imports: [RouterLink, TranslatePipe, GradeLevelPipe],
  template: `
    @if (data(); as d) {
      <h2>{{ 'school.dashboard.title' | translate }}</h2>
      <div class="kpis">
        <div><span class="label">{{ 'school.dashboard.students' | translate }}</span><strong>{{ d.students }}</strong>
          <small>{{ 'school.dashboard.signedIn' | translate: { count: d.signedIn } }}</small></div>
        <div><span class="label">{{ 'school.dashboard.enrollments' | translate }}</span><strong>{{ d.enrollments }}</strong>
          <small>{{ 'school.dashboard.completed' | translate: { count: d.completed } }}</small></div>
        <div><span class="label">{{ 'school.dashboard.progress' | translate }}</span><strong>{{ d.averageProgress }} %</strong></div>
        <div><span class="label">{{ 'school.dashboard.certificates' | translate }}</span><strong>{{ d.certificates }}</strong></div>
      </div>

      @if (d.enrollments === 0) {
        <p class="muted">{{ 'school.dashboard.empty' | translate }}</p>
      } @else {
        <div class="cols">
          <div class="card">
            <h3>{{ 'school.dashboard.byLevel' | translate }}</h3>
            @for (l of d.levels; track l.level.id) {
              <div class="row">
                <span class="name">{{ l.level | gradeLevel }}</span>
                <span class="bar"><span class="fill" [style.width.%]="l.averageProgress"></span></span>
                <span class="val">{{ l.averageProgress }} % · {{ 'school.dashboard.levelLine' | translate: { students: l.students, enrollments: l.enrollments, certificates: l.certificates } }}</span>
              </div>
            }
          </div>
          <div class="card">
            <h3>{{ 'school.dashboard.byCourse' | translate }}</h3>
            @for (c of d.courses; track c.courseId) {
              <div class="row">
                <a class="name" [routerLink]="['/courses', c.slug]">{{ c.title }}</a>
                <span class="bar"><span class="fill" [style.width.%]="c.averageProgress"></span></span>
                <span class="val">{{ c.averageProgress }} % · {{ 'school.dashboard.courseLine' | translate: { enrollments: c.enrollments, certificates: c.certificates } }}</span>
              </div>
            }
          </div>
        </div>
      }
    }
  `,
  styles: `
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 0.75rem; }
    .kpis div { display: flex; flex-direction: column; gap: 0.15rem; padding: 0.9rem 1.1rem; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #fff); }
    .label { color: var(--muted, #64748b); font-size: 0.8rem; font-weight: 600; }
    .kpis strong { font-size: 1.5rem; }
    .kpis small { color: var(--muted, #64748b); font-size: 0.78rem; }
    .cols { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(360px, 100%), 1fr)); gap: 1rem; margin-top: 1rem; }
    .card { display: flex; flex-direction: column; gap: 0.6rem; padding: 1rem 1.2rem; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #fff); }
    h3 { margin: 0 0 0.25rem; font-size: 0.95rem; }
    .row { display: grid; grid-template-columns: minmax(0, 1.2fr) minmax(60px, 1fr); gap: 0.25rem 0.75rem; align-items: center; font-size: 0.86rem; }
    .name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .bar { height: 8px; overflow: hidden; border-radius: 999px; background: var(--border, #dbe3ef); }
    .fill { display: block; height: 100%; border-radius: 999px; background: var(--accent, #2563eb); }
    .val { grid-column: 1 / -1; color: var(--muted, #64748b); font-size: 0.78rem; }
    .muted { color: var(--muted, #64748b); }
  `,
})
export class SchoolDashboardComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  readonly data = signal<SchoolDashboard | null>(null);

  ngOnInit(): void {
    this.api.dashboard().subscribe({ next: (d) => this.data.set(d), error: () => this.data.set(null) });
  }
}
