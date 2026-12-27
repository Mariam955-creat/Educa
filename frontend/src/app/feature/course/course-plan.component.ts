import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';

import { CourseApiService } from '../../core/courses/course-api.service';
import { CourseDetail } from '../../core/courses/course.models';
import { EnrollmentApiService } from '../../core/enrollments/enrollment-api.service';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { CourseGrade, CourseQuizzes } from '../../core/quiz/quiz.models';
import { CourseProgramComponent } from './course-program.component';

/**
 * Programme d'un cours (`/courses/:slug/plan`), ouvert par « Commencer / Reprendre le cours » : sections, leçons,
 * tests et examen final ; chaque ligne ouvre le lecteur à cette étape. Réservé aux inscrits.
 */
@Component({
  selector: 'app-course-plan',
  imports: [RouterLink, TranslatePipe, CourseProgramComponent],
  template: `
    @if (course(); as c) {
      <div class="plan">
        <a class="back" [routerLink]="['/courses', c.slug]">← {{ 'player.backToCourse' | translate }}</a>
        <h1>{{ c.title }}</h1>
        <div class="progress" [attr.aria-label]="progress() + ' %'">
          <span class="track"><span [style.width.%]="progress()"></span></span>
          <strong>{{ progress() }} %</strong>
        </div>
        <app-course-program [course]="c" [quizzes]="quizzes()" [grade]="grade()" [completedIds]="completedIds()" />
      </div>
    } @else if (error()) {
      <p class="form-error">{{ 'course.loadError' | translate }}</p>
    } @else {
      <p class="muted">{{ 'common.loading' | translate }}</p>
    }
  `,
  styles: `
    .plan { max-width: 860px; margin: 0 auto; padding: 1.5rem 1rem 3rem; }
    .back { font-size: 0.9rem; font-weight: 600; color: var(--accent, #2563eb); text-decoration: none; }
    .back:hover { text-decoration: underline; }
    h1 { margin: 0.75rem 0 0.6rem; font-size: 1.6rem; }
    .progress { display: flex; align-items: center; gap: 0.75rem; }
    .track { flex: 1; max-width: 22rem; height: 8px; border-radius: 999px; background: var(--border, #e5e7eb); overflow: hidden; }
    .track span { display: block; height: 100%; border-radius: inherit; background: var(--success, #10b981); }
    app-course-program { margin-top: 1.5rem; }
  `,
})
export class CoursePlanComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly courseApi = inject(CourseApiService);
  private readonly enrollmentApi = inject(EnrollmentApiService);
  private readonly quizApi = inject(QuizApiService);

  readonly course = signal<CourseDetail | null>(null);
  readonly quizzes = signal<CourseQuizzes | null>(null);
  readonly grade = signal<CourseGrade | null>(null);
  readonly completedIds = signal<number[]>([]);
  readonly progress = signal(0);
  readonly error = signal(false);

  ngOnInit(): void {
    const slug = this.route.snapshot.paramMap.get('slug') ?? '';
    this.courseApi.detail(slug, true).subscribe({
      next: (course) => {
        if (!course.contentsVisible) {
          void this.router.navigate(['/courses', slug]);
          return;
        }
        forkJoin({
          progress: this.enrollmentApi.courseProgress(course.id),
          quizzes: this.quizApi.courseQuizzes(course.id),
          grade: this.quizApi.courseGrade(course.id),
        }).subscribe({
          next: ({ progress, quizzes, grade }) => {
            this.completedIds.set(progress.completedContentIds);
            this.progress.set(progress.progressPercent);
            this.quizzes.set(quizzes);
            this.grade.set(grade);
            this.course.set(course);
          },
          error: () => this.error.set(true),
        });
      },
      error: () => this.error.set(true),
    });
  }
}
