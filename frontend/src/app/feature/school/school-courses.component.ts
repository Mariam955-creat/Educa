import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';

import { EnrollmentApiService } from '../../core/enrollments/enrollment-api.service';
import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { GradeLevelPipe } from '../../core/school/grade-level.pipe';
import { SchoolApiService } from '../../core/school/school-api.service';
import { SchoolCourses } from '../../core/school/school.models';
import { CourseCardComponent } from '../../shared/course-card/course-card.component';

/** Accueil d'un élève d'école : les cours de son niveau inclus dans la licence, ceux qu'il suit déjà en tête. */
@Component({
  selector: 'app-school-courses',
  imports: [RouterLink, TranslatePipe, LocalDatePipe, GradeLevelPipe, CourseCardComponent],
  template: `
    <section class="hero">
      <div class="hero-inner">
        @if (data(); as d) {
          <h1>{{ d.schoolName }}</h1>
          <p class="lead">
            {{ 'school.access.level' | translate: { level: (d.gradeLevel | gradeLevel) } }}
            @if (d.licenseActive && d.licenseEndsAt) {
              · {{ 'school.access.until' | translate: { date: (d.licenseEndsAt | localDate: 'long' : lang.current()) } }}
            }
          </p>
        } @else {
          <h1>{{ 'school.access.nav' | translate }}</h1>
        }
      </div>
    </section>

    <section class="page">
      @if (error()) {
        <p class="notice" role="alert">{{ 'school.my.error' | translate }}</p>
      }
      @if (data(); as d) {
        @if (!d.licenseActive) {
          <p class="notice">{{ 'school.access.licenseInactive' | translate }}</p>
        }
        @if (started().length > 0) {
          <h2>{{ 'school.access.started' | translate }}</h2>
          <div class="grid-cards">
            @for (c of started(); track c.id) {
              <app-course-card [course]="c" [schoolView]="true" />
            }
          </div>
        }
        <h2>{{ (started().length > 0 ? 'school.access.others' : 'school.access.available') | translate }}</h2>
        @if (others().length === 0) {
          <p class="muted">{{ (d.courses.length === 0 ? 'school.access.empty' : 'school.access.allStarted') | translate }}</p>
        } @else {
          <div class="grid-cards">
            @for (c of others(); track c.id) {
              <app-course-card [course]="c" [schoolView]="true" />
            }
          </div>
        }
        <p class="muted small">{{ 'school.access.personalHint' | translate }} <a routerLink="/catalog">{{ 'nav.discover' | translate }}</a></p>
      } @else if (!error()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './school-pages.scss',
  styles: `
    .grid-cards { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 1rem; }
    @media (max-width: 1100px) { .grid-cards { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
    @media (max-width: 800px) { .grid-cards { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
    @media (max-width: 520px) { .grid-cards { grid-template-columns: 1fr; } }
    .small { margin-top: 2rem; font-size: 0.85rem; }
  `,
})
export class SchoolCoursesComponent implements OnInit {
  private readonly api = inject(SchoolApiService);
  private readonly enrollments = inject(EnrollmentApiService);
  readonly lang = inject(LanguageService);

  readonly data = signal<SchoolCourses | null>(null);
  readonly enrolledIds = signal<Set<number>>(new Set());
  readonly error = signal(false);

  readonly started = computed(() => (this.data()?.courses ?? []).filter((c) => this.enrolledIds().has(c.id)));
  readonly others = computed(() => (this.data()?.courses ?? []).filter((c) => !this.enrolledIds().has(c.id)));

  ngOnInit(): void {
    forkJoin([this.api.myCourses(this.lang.current()), this.enrollments.myEnrollments()]).subscribe({
      next: ([data, enrollments]) => {
        this.data.set(data);
        this.enrolledIds.set(new Set(enrollments.map((e) => e.courseId)));
      },
      error: () => this.error.set(true),
    });
  }
}
