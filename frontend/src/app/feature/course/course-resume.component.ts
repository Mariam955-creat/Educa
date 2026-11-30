import { Component, ElementRef, computed, effect, inject, input } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { CourseDetail } from '../../core/courses/course.models';
import { CourseGrade, CourseQuizzes } from '../../core/quiz/quiz.models';

export interface NextStep {
  kind: 'content' | 'quiz';
  id: number;
  title: string;
}

/**
 * Première étape non terminée, dans l'ordre du cours : contenus d'un chapitre, puis son contrôle, et enfin
 * l'examen final. `null` quand tout est fait.
 */
export function nextStep(
  course: CourseDetail,
  completedIds: number[],
  quizzes: CourseQuizzes,
  grade: CourseGrade,
): NextStep | null {
  for (const chapter of course.chapters) {
    const content = chapter.contents.find((c) => !completedIds.includes(c.id));
    if (content) return { kind: 'content', id: content.id, title: content.title };
    const control = quizzes.controls.find((q) => q.chapterId === chapter.id);
    if (control && !grade.controls.some((c) => c.quizId === control.quizId && c.attempts > 0)) {
      return { kind: 'quiz', id: control.quizId, title: control.title };
    }
  }
  const exam = quizzes.finalExam;
  return exam && grade.finalExamBestScore === null && grade.finalExamUnlocked
    ? { kind: 'quiz', id: exam.quizId, title: exam.title }
    : null;
}

/** Bandeau « Reprendre » de la page d'un cours ; `?resume=1` (tableau de bord) amène directement à l'étape. */
@Component({
  selector: 'app-course-resume',
  imports: [RouterLink, TranslatePipe],
  template: `
    @if (step(); as s) {
      <div class="resume">
        <p>
          <span>{{ (started() ? 'course.resumeAt' : 'course.startWith') | translate }}</span>
          <strong>{{ s.title }}</strong>
        </p>
        @if (s.kind === 'content') {
          <button type="button" (click)="goTo(s.id)">{{ (started() ? 'course.resume' : 'course.start') | translate }}</button>
        } @else {
          <a [routerLink]="['/quizzes', s.id]">{{ 'course.resume' | translate }}</a>
        }
      </div>
    }
  `,
  styles: `
    .resume { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.75rem; margin: 1.25rem 0; padding: 0.9rem 1.1rem; border-left: 4px solid var(--accent, #2563eb); border-radius: 8px; background: var(--accent-soft, #eff6ff); }
    p { display: flex; flex-direction: column; gap: 0.15rem; min-width: 0; margin: 0; overflow-wrap: anywhere; }
    span { color: var(--muted); font-size: 0.82rem; }
    button, a { padding: 0.55rem 1.1rem; border: 0; border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font: inherit; font-weight: 600; text-decoration: none; cursor: pointer; }
  `,
})
export class CourseResumeComponent {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private scrollPending = inject(ActivatedRoute).snapshot.queryParamMap.has('resume');

  readonly course = input.required<CourseDetail>();
  readonly completedIds = input.required<number[]>();
  readonly quizzes = input.required<CourseQuizzes>();
  readonly grade = input.required<CourseGrade>();

  readonly step = computed(() => nextStep(this.course(), this.completedIds(), this.quizzes(), this.grade()));
  readonly started = computed(() => this.completedIds().length > 0);

  constructor() {
    effect(() => {
      const step = this.step();
      if (!step || !this.scrollPending) return;
      this.scrollPending = false;
      setTimeout(() => {
        if (step.kind === 'content') this.goTo(step.id);
        else this.host.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'center' });
      });
    });
  }

  goTo(contentId: number): void {
    const element = document.getElementById('content-' + contentId);
    element?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    element?.focus({ preventScroll: true });
  }
}
