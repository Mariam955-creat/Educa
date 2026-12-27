import { Component, computed, effect, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { ChapterItem, ContentItem, CourseDetail } from '../../core/courses/course.models';
import { CourseGrade, CourseQuizzes, QuizRef } from '../../core/quiz/quiz.models';

/**
 * Programme d'un cours (page du cours, apprenant inscrit) : sections dépliables numérotées, avec leur avancement ;
 * leçons, tests de leçon et contrôle de chaque section, puis l'examen final. Chaque ligne ouvre le lecteur à cette étape.
 */
@Component({
  selector: 'app-course-program',
  imports: [RouterLink, TranslatePipe],
  templateUrl: './course-program.component.html',
  styleUrl: './course-program.component.scss',
})
export class CourseProgramComponent {
  readonly course = input.required<CourseDetail>();
  readonly quizzes = input<CourseQuizzes | null>(null);
  readonly grade = input<CourseGrade | null>(null);
  readonly completedIds = input<number[]>([]);

  /** Sections dépliées (la première l'est à l'ouverture). */
  readonly open = signal<Set<number>>(new Set());
  readonly lessonCount = computed(() => this.course().chapters.reduce((n, ch) => n + ch.contents.length, 0));
  readonly allOpen = computed(() => this.course().chapters.every((ch) => this.open().has(ch.id)));

  constructor() {
    let courseId: number | null = null;
    effect(() => {
      const c = this.course();
      if (c.id !== courseId) {
        courseId = c.id;
        this.open.set(new Set(c.chapters.length ? [c.chapters[0].id] : []));
      }
    });
  }

  toggle(id: number): void {
    this.open.update((set) => {
      const copy = new Set(set);
      if (copy.has(id)) copy.delete(id);
      else copy.add(id);
      return copy;
    });
  }

  toggleAll(): void {
    this.open.set(this.allOpen() ? new Set() : new Set(this.course().chapters.map((ch) => ch.id)));
  }

  isDone(content: ContentItem): boolean {
    return this.completedIds().includes(content.id);
  }

  doneCount(chapter: ChapterItem): number {
    return chapter.contents.filter((c) => this.isDone(c)).length;
  }

  percent(chapter: ChapterItem): number {
    return chapter.contents.length ? Math.round((this.doneCount(chapter) / chapter.contents.length) * 100) : 0;
  }

  testsOf(chapter: ChapterItem): number {
    return chapter.contents.filter((c) => this.lessonTestFor(c.id)).length + (this.controlFor(chapter.id) ? 1 : 0);
  }

  controlFor(chapterId: number): QuizRef | undefined {
    return this.quizzes()?.controls.find((q) => q.chapterId === chapterId);
  }

  lessonTestFor(contentId: number): QuizRef | undefined {
    return this.quizzes()?.lessonTests?.find((q) => q.contentId === contentId);
  }

  /** Test validé : réussi, ou toutes ses tentatives utilisées (règle du serveur). */
  validated(quizId: number): boolean {
    return this.grade()?.controls.find((c) => c.quizId === quizId)?.passed ?? false;
  }

  best(quizId: number): number | null {
    const c = this.grade()?.controls.find((x) => x.quizId === quizId);
    return c && c.attempts > 0 ? c.bestScore : null;
  }

  /** Icône du support principal d'une leçon. */
  icon(l: ContentItem): string {
    return l.hasVideo ? '▶' : l.hasFile ? '📄' : '📖';
  }
}
