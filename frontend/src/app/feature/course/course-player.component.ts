import { Component, DestroyRef, OnDestroy, OnInit, computed, inject, signal, WritableSignal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { forkJoin } from 'rxjs';

import { CourseApiService } from '../../core/courses/course-api.service';
import { ChapterItem, ContentItem, CourseDetail } from '../../core/courses/course.models';
import { EnrollmentApiService } from '../../core/enrollments/enrollment-api.service';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { CourseGrade, CourseQuizzes, QuizRef } from '../../core/quiz/quiz.models';
import { AssistantChatComponent } from '../../shared/assistant-chat/assistant-chat.component';
import { CourseReviewsComponent } from './course-reviews.component';
import { LessonViewComponent } from './lesson-view.component';

/** Une étape du parcours : une leçon, le contrôle d'un chapitre, ou l'examen final. */
export type PlayerStep =
  | { key: string; kind: 'lesson'; chapter: ChapterItem; content: ContentItem; number: number; count: number }
  /** Contrôle de chapitre, ou test de la leçon {@code lesson} quand il est renseigné. */
  | { key: string; kind: 'control'; chapter: ChapterItem; quiz: QuizRef; lesson: ContentItem | null }
  | { key: string; kind: 'exam'; quiz: QuizRef };

type Tab = 'overview' | 'assistant' | 'reviews';

/**
 * Lecteur de cours (à la manière d'Udemy) : barre du cours en haut, une seule étape affichée à la fois, navigation
 * Précédent / Suivant, onglets sous la leçon, et panneau « Contenu du cours » (sections dépliables, cases cochées,
 * contrôle à la fin de chaque section, examen final). L'étape courante est dans l'adresse (`?step=l12`, `q5`).
 */
@Component({
  selector: 'app-course-player',
  imports: [RouterLink, TranslatePipe, AssistantChatComponent, CourseReviewsComponent, LessonViewComponent],
  templateUrl: './course-player.component.html',
  styleUrl: './course-player.component.scss',
})
export class CoursePlayerComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly courseApi = inject(CourseApiService);
  private readonly enrollmentApi = inject(EnrollmentApiService);
  private readonly quizApi = inject(QuizApiService);

  readonly course = signal<CourseDetail | null>(null);
  readonly quizzes = signal<CourseQuizzes | null>(null);
  readonly grade = signal<CourseGrade | null>(null);
  readonly completedIds = signal<number[]>([]);
  readonly progress = signal(0);
  readonly loading = signal(true);
  readonly error = signal(false);
  readonly busy = signal(false);
  readonly stepKey = signal<string | null>(null);
  readonly tab = signal<Tab>('overview');
  /** Sections repliées dans le panneau (par défaut, toutes ouvertes). */
  readonly collapsed = signal<Set<number>>(new Set());
  /** Panneau « Contenu du cours » ouvert (écrans étroits). */
  readonly outlineOpen = signal(false);
  /** Vidéo de la leçon (lue sur place), chargée à la demande. */
  readonly mediaUrl = signal<string | null>(null);
  /** Photo de la leçon, chargée à la demande. */
  readonly imageUrl = signal<string | null>(null);

  /** Toutes les étapes, dans l'ordre du cours. */
  readonly steps = computed<PlayerStep[]>(() => {
    const c = this.course();
    if (!c) return [];
    const q = this.quizzes();
    const steps: PlayerStep[] = [];
    for (const chapter of c.chapters) {
      chapter.contents.forEach((content, i) => {
        steps.push({ key: 'l' + content.id, kind: 'lesson', chapter, content, number: i + 1, count: chapter.contents.length });
        const test = q?.lessonTests?.find((x) => x.contentId === content.id);
        if (test) steps.push({ key: 'q' + test.quizId, kind: 'control', chapter, quiz: test, lesson: content });
      });
      const control = q?.controls.find((x) => x.chapterId === chapter.id);
      if (control) steps.push({ key: 'q' + control.quizId, kind: 'control', chapter, quiz: control, lesson: null });
    }
    if (q?.finalExam) steps.push({ key: 'q' + q.finalExam.quizId, kind: 'exam', quiz: q.finalExam });
    return steps;
  });

  readonly current = computed<PlayerStep | null>(() => {
    const steps = this.steps();
    return steps.find((s) => s.key === this.stepKey()) ?? this.resumeStep() ?? steps[0] ?? null;
  });
  readonly index = computed(() => this.steps().findIndex((s) => s.key === this.current()?.key));
  readonly previous = computed(() => this.steps()[this.index() - 1] ?? null);
  readonly next = computed(() => this.steps()[this.index() + 1] ?? null);

  readonly lessonCount = computed(() => this.steps().filter((s) => s.kind === 'lesson').length);
  readonly lessonsDone = computed(() => this.steps().filter((s) => s.kind === 'lesson' && this.isDone(s.content)).length);

  ngOnInit(): void {
    const slug = this.route.snapshot.paramMap.get('slug')!;
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      this.stepKey.set(params.get('step'));
      this.outlineOpen.set(false);
      this.loadMedia();
      window.scrollTo({ top: 0 });
    });
    this.courseApi.detail(slug, true).subscribe({
      next: (course) => {
        if (!course.contentsVisible) {
          void this.router.navigate(['/courses', slug]);
          return;
        }
        this.course.set(course);
        forkJoin({
          progress: this.enrollmentApi.courseProgress(course.id),
          quizzes: this.quizApi.courseQuizzes(course.id),
        }).subscribe({
          next: ({ progress, quizzes }) => {
            this.completedIds.set(progress.completedContentIds);
            this.progress.set(progress.progressPercent);
            this.quizzes.set(quizzes);
            this.loading.set(false);
            this.loadMedia();
          },
          error: () => {
            this.error.set(true);
            this.loading.set(false);
          },
        });
        this.refreshGrade();
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  ngOnDestroy(): void {
    this.revokeMedia();
  }

  /** L'étape suivante est le test de la leçon courante. */
  nextIsTest(): boolean {
    const n = this.next();
    return n?.kind === 'control' && n.lesson !== null;
  }

  isDone(content: ContentItem): boolean {
    return this.completedIds().includes(content.id);
  }

  /** Meilleur score d'un contrôle, ou null s'il n'a jamais été passé. */
  bestScore(quizId: number): number | null {
    const c = this.grade()?.controls.find((x) => x.quizId === quizId);
    return c && c.attempts > 0 ? c.bestScore : null;
  }

  /** Test intermédiaire validé : réussi, ou toutes ses tentatives utilisées (règle du serveur). */
  isValidated(quizId: number): boolean {
    return this.grade()?.controls.find((x) => x.quizId === quizId)?.passed ?? false;
  }

  /** Icônes des supports remplis d'une leçon, dans l'ordre d'affichage. */
  supportIcons(l: ContentItem): string {
    return [l.hasVideo && '▶', l.textBody && '📖', l.hasImage && '🖼', l.hasFile && '📄', l.exerciseBody && '✍']
      .filter(Boolean)
      .join(' ');
  }

  stepDone(step: PlayerStep): boolean {
    if (step.kind === 'lesson') return this.isDone(step.content);
    if (step.kind === 'control') return this.isValidated(step.quiz.quizId);
    return this.grade()?.finalExamBestScore != null;
  }

  /** Avancement d'une section : leçons terminées / leçons. */
  chapterDone(chapter: ChapterItem): number {
    return chapter.contents.filter((c) => this.isDone(c)).length;
  }

  stepsOf(chapter: ChapterItem): PlayerStep[] {
    return this.steps().filter((s) => s.kind !== 'exam' && s.chapter.id === chapter.id);
  }

  examStep(): PlayerStep | null {
    return this.steps().find((s) => s.kind === 'exam') ?? null;
  }

  toggleChapter(id: number): void {
    this.collapsed.update((set) => {
      const copy = new Set(set);
      if (copy.has(id)) copy.delete(id);
      else copy.add(id);
      return copy;
    });
  }

  go(step: PlayerStep | null): void {
    if (step) void this.router.navigate([], { relativeTo: this.route, queryParams: { step: step.key } });
  }

  /** Marque la leçon comme terminée ; `andContinue` passe ensuite à l'étape suivante. */
  complete(andContinue: boolean): void {
    const step = this.current();
    if (!step || step.kind !== 'lesson') return;
    if (this.isDone(step.content)) {
      if (andContinue) this.go(this.next());
      return;
    }
    this.busy.set(true);
    this.enrollmentApi.completeContent(step.content.id).subscribe({
      next: (p) => {
        this.completedIds.set(p.completedContentIds);
        this.progress.set(p.progressPercent);
        this.busy.set(false);
        this.refreshGrade();
        if (andContinue) this.go(this.next());
      },
      error: () => this.busy.set(false),
    });
  }

  openFile(content: ContentItem): void {
    this.courseApi.lessonFile(content.id, 'document').subscribe((blob) => {
      const url = URL.createObjectURL(blob);
      window.open(url, '_blank');
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
    });
  }

  /** Lien vers un quiz, avec le chemin du retour vers cette étape du lecteur. */
  quizQuery(step: PlayerStep): Record<string, string> {
    return { course: this.course()?.slug ?? '', step: step.key };
  }

  /** Première étape non validée (leçon non lue, test ou contrôle non validé), sinon l'examen final. */
  private resumeStep(): PlayerStep | null {
    const steps = this.steps();
    return steps.find((s) => s.kind !== 'exam' && !this.stepDone(s)) ?? steps.find((s) => s.kind === 'exam') ?? null;
  }

  private refreshGrade(): void {
    const c = this.course();
    if (c) this.quizApi.courseGrade(c.id).subscribe({ next: (g) => this.grade.set(g), error: () => undefined });
  }

  /** Vidéo et photo se chargent (requête authentifiée) quand on arrive sur la leçon. */
  private loadMedia(): void {
    this.revokeMedia();
    const step = this.current();
    if (step?.kind !== 'lesson') return;
    const id = step.content.id;
    const load = (slot: 'video' | 'image', target: WritableSignal<string | null>) =>
      this.courseApi.lessonFile(id, slot).subscribe({
        next: (blob) => {
          const still = this.current();
          if (still?.kind === 'lesson' && still.content.id === id) target.set(URL.createObjectURL(blob));
        },
        error: () => undefined,
      });
    if (step.content.hasVideo) load('video', this.mediaUrl);
    if (step.content.hasImage) load('image', this.imageUrl);
  }

  private revokeMedia(): void {
    for (const s of [this.mediaUrl, this.imageUrl]) {
      const url = s();
      if (url) URL.revokeObjectURL(url);
      s.set(null);
    }
  }
}
