import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { CourseApiService } from '../../core/courses/course-api.service';
import { ContentItem, CourseDetail } from '../../core/courses/course.models';
import { CourseLanguage, LanguageApiService } from '../../core/language/language-api.service';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { CourseQuizzes, QuizRef } from '../../core/quiz/quiz.models';
import { CourseFormSubmit, CourseInfoFormComponent } from './course-info-form.component';
import { CourseReviewBannerComponent } from './course-review-banner.component';
import { CourseSchoolAccessComponent } from './course-school-access.component';
import { LessonEditorComponent } from './lesson-editor.component';

interface ChapterTranslationDraft {
  chapterId: number;
  originalTitle: string;
  title: string;
}

interface TranslationDraft {
  courseTitle: string;
  courseDescription: string;
  chapters: ChapterTranslationDraft[];
}

type EditorStep = 'info' | 'pricing' | 'media' | 'program' | 'schools' | 'translations';

@Component({
  selector: 'app-course-editor',
  imports: [
    NgTemplateOutlet,
    LessonEditorComponent,
    FormsModule,
    ReactiveFormsModule,
    RouterLink,
    TranslatePipe,
    CourseInfoFormComponent,
    CourseReviewBannerComponent,
    CourseSchoolAccessComponent,
  ],
  templateUrl: './course-editor.component.html',
  styleUrl: './course-editor.component.scss',
})
export class CourseEditorComponent implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(CourseApiService);
  private readonly quizApi = inject(QuizApiService);
  private readonly languageApi = inject(LanguageApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  readonly course = signal<CourseDetail | null>(null);
  /** Aperçu de la couverture (URL objet) : lu avec le jeton, la couverture d'un brouillon n'est pas publique. */
  readonly coverPreview = signal<string | null>(null);
  /** Vidéo de démo chargée avec le jeton (URL locale), pour la revoir avant publication. */
  readonly previewVideo = signal<string | null>(null);
  readonly quizzes = signal<CourseQuizzes | null>(null);
  readonly languages = signal<CourseLanguage[]>([]);
  readonly isNew = computed(() => this.course() === null);

  /** Étapes de l'assistant ; l'étape courante est gardée dans l'URL (?step=). */
  readonly steps = ['info', 'pricing', 'media', 'program', 'schools', 'translations'] as const;
  readonly step = signal<EditorStep>('info');
  readonly stepIndex = computed(() => this.steps.indexOf(this.step()));
  /** Langues actives + langue déjà choisie par ce cours, même si désactivée depuis (évite de perdre la sélection visuelle). */
  readonly selectableLanguages = computed<CourseLanguage[]>(() => {
    const active = this.languages();
    const current = this.course()?.language;
    if (!current || active.some((l) => l.code === current)) return active;
    return [...active, { code: current, name: current.toUpperCase(), active: false }];
  });
  readonly saving = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);
  /** Leçon ouverte dans l'éditeur de leçon. */
  readonly editingLessonId = signal<number | null>(null);
  readonly editingLesson = computed<ContentItem | null>(() => {
    const id = this.editingLessonId();
    for (const ch of this.course()?.chapters ?? []) {
      const found = ch.contents.find((x) => x.id === id);
      if (found) return found;
    }
    return null;
  });

  readonly translationLanguages = signal<string[]>([]);
  readonly selectedTranslationLang = signal('');
  readonly translationDraft = signal<TranslationDraft | null>(null);
  readonly translationLoading = signal(false);

  lessonTestFor(contentId: number): QuizRef | undefined {
    return this.quizzes()?.lessonTests.find((q) => q.contentId === contentId);
  }

  /** Supports remplis d'une leçon, dans l'ordre d'affichage du lecteur. */
  supportsOf(l: ContentItem): string[] {
    const keys: string[] = [];
    if (l.hasVideo) keys.push('video');
    if (l.textBody) keys.push('text');
    if (l.hasImage) keys.push('image');
    if (l.hasFile) keys.push('document');
    if (l.exerciseBody) keys.push('exercise');
    return keys;
  }

  toggleLesson(id: number): void {
    this.editingLessonId.update((cur) => (cur === id ? null : id));
  }

  controlFor(chapterId: number): QuizRef | undefined {
    return this.quizzes()?.controls.find((q) => q.chapterId === chapterId);
  }

  createControl(chapterId: number): void {
    this.quizApi.createControl(chapterId, 'Contrôle de chapitre').subscribe((q) => {
      void this.router.navigate(['/instructor/quizzes', q.id, 'edit']);
    });
  }

  createFinalExam(): void {
    const c = this.course();
    if (!c) return;
    this.quizApi.createFinalExam(c.id, 'Examen final').subscribe((q) => {
      void this.router.navigate(['/instructor/quizzes', q.id, 'edit']);
    });
  }

  readonly chapterForm = this.fb.nonNullable.group({
    title: ['', [Validators.required]],
    position: [1, [Validators.required, Validators.min(1)]],
  });

  readonly contentForm = this.fb.nonNullable.group({
    chapterId: [0, [Validators.required, Validators.min(1)]],
    title: ['', [Validators.required]],
    position: [1, [Validators.required, Validators.min(1)]],
  });

  goTo(step: EditorStep): void {
    if (!this.canOpen(step)) return;
    this.step.set(step);
    this.editingLessonId.set(null);
    void this.router.navigate([], { queryParams: { step }, queryParamsHandling: 'merge', replaceUrl: true });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  /** Avant la création du cours, seules les étapes du formulaire (informations, prix) sont ouvertes. */
  canOpen(step: EditorStep): boolean {
    return !this.isNew() || step === 'info' || step === 'pricing';
  }

  move(delta: number): void {
    const next = this.steps[this.stepIndex() + delta];
    if (next) this.goTo(next);
  }

  ngOnInit(): void {
    const wanted = this.route.snapshot.queryParamMap.get('step') as EditorStep | null;
    if (wanted && this.steps.includes(wanted)) {
      this.step.set(wanted);
    }
    this.languageApi.active().subscribe({ next: (list) => this.languages.set(list), error: () => undefined });
    const slug = this.route.snapshot.paramMap.get('slug');
    if (slug) {
      this.loadCourse(slug);
    }
  }

  ngOnDestroy(): void {
    this.setCoverPreview(null);
  }

  onCoverPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const c = this.course();
    input.value = '';
    if (!file || !c) return;
    this.api.uploadCover(c.id, file).subscribe({
      next: () => {
        this.flash(this.translate.instant('courseEditor.coverSaved'));
        this.loadCourse(c.slug);
      },
      error: (err: HttpErrorResponse) => {
        this.flash(err.error?.message ?? this.translate.instant('courseEditor.coverError'), true);
      },
    });
  }

  onPreviewPicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const c = this.course();
    input.value = '';
    if (!file || !c) return;
    this.api.uploadPreview(c.id, file).subscribe({
      next: () => {
        this.flash(this.translate.instant('courseEditor.previewSaved'));
        this.loadCourse(c.slug);
      },
      error: (err) => this.flash(err.error?.message ?? this.translate.instant('courseEditor.previewError'), true),
    });
  }

  removePreview(): void {
    const c = this.course();
    if (!c) return;
    this.api.removePreview(c.id).subscribe(() => this.loadCourse(c.slug));
  }

  removeCover(): void {
    const c = this.course();
    if (!c) return;
    this.api.removeCover(c.id).subscribe(() => this.loadCourse(c.slug));
  }

  saveCourse({ value, cover }: CourseFormSubmit): void {
    const current = this.course();
    const request$ = current ? this.api.updateCourse(current.id, value) : this.api.createCourse(value);
    this.saving.set(true);

    request$.subscribe({
      next: (summary) => {
        this.flash(this.translate.instant('courseEditor.saved'));
        if (current) {
          this.saving.set(false);
          this.loadCourse(summary.slug);
          return;
        }
        // Création : la couverture choisie dans le formulaire est téléversée une fois le cours créé
        const openEditor = () => {
          this.saving.set(false);
          void this.router.navigate(['/instructor/courses', summary.slug, 'edit'], { queryParams: { step: 'media' } });
        };
        if (!cover) {
          openEditor();
          return;
        }
        this.api.uploadCover(summary.id, cover).subscribe({
          next: openEditor,
          error: (err: HttpErrorResponse) => {
            this.flash(err.error?.message ?? this.translate.instant('courseEditor.coverError'), true);
            openEditor();
          },
        });
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.flash(err.error?.message ?? this.translate.instant('courseEditor.saveError'), true);
      },
    });
  }

  addChapter(): void {
    const c = this.course();
    if (!c || this.chapterForm.invalid) {
      this.chapterForm.markAllAsTouched();
      return;
    }
    this.api.addChapter(c.id, this.chapterForm.getRawValue()).subscribe(() => {
      this.chapterForm.reset({ title: '', position: c.chapters.length + 1 });
      this.loadCourse(c.slug);
    });
  }

  deleteChapter(chapterId: number): void {
    const c = this.course();
    if (!c || !confirm(this.translate.instant('courseEditor.confirmDeleteChapter'))) return;
    this.api.deleteChapter(chapterId).subscribe(() => this.loadCourse(c.slug));
  }

  addContent(): void {
    const c = this.course();
    if (!c || this.contentForm.invalid) {
      this.contentForm.markAllAsTouched();
      return;
    }
    const value = this.contentForm.getRawValue();
    this.api
      .addContent(value.chapterId, { title: value.title, position: value.position })
      .subscribe((content) => {
        // la leçon est créée vide : ses supports se remplissent dans l'éditeur de leçon, ouvert aussitôt
        this.editingLessonId.set(content.id);
        this.contentForm.patchValue({ title: '', position: value.position + 1 });
        this.loadCourse(c.slug);
      });
  }

  deleteContent(contentId: number): void {
    const c = this.course();
    if (!c) return;
    if (this.editingLessonId() === contentId) this.editingLessonId.set(null);
    this.api.deleteContent(contentId).subscribe(() => this.loadCourse(c.slug));
  }

  selectTranslationLang(lang: string): void {
    this.selectedTranslationLang.set(lang);
    const c = this.course();
    if (!c || !lang) {
      this.translationDraft.set(null);
      return;
    }
    this.translationLoading.set(true);
    this.api.translation(c.id, lang).subscribe({
      next: (edit) => {
        this.translationDraft.set({
          courseTitle: edit.courseTitle ?? '',
          courseDescription: edit.courseDescription ?? '',
          chapters: edit.chapters.map((ch) => ({
            chapterId: ch.chapterId,
            originalTitle: ch.originalTitle,
            title: ch.translatedTitle ?? '',
          })),
        });
        this.translationLoading.set(false);
      },
      error: () => this.translationLoading.set(false),
    });
  }

  saveTranslation(): void {
    const c = this.course();
    const draft = this.translationDraft();
    const lang = this.selectedTranslationLang();
    if (!c || !draft || !lang || !draft.courseTitle.trim()) return;

    this.api
      .saveTranslation(c.id, lang, {
        courseTitle: draft.courseTitle,
        courseDescription: draft.courseDescription,
        chapters: draft.chapters.map((ch) => ({ chapterId: ch.chapterId, title: ch.title })),
      })
      .subscribe({
        next: () => {
          this.flash(this.translate.instant('courseEditor.translations.saved'));
          this.loadTranslationLanguages(c.id);
        },
        error: (err: HttpErrorResponse) => {
          this.flash(
            err.error?.message ?? this.translate.instant('courseEditor.translations.saveError'),
            true,
          );
        },
      });
  }

  deleteTranslation(): void {
    const c = this.course();
    const lang = this.selectedTranslationLang();
    if (!c || !lang) return;
    if (!confirm(this.translate.instant('courseEditor.translations.confirmDelete'))) return;

    this.api.deleteTranslation(c.id, lang).subscribe(() => {
      this.translationDraft.set(null);
      this.selectedTranslationLang.set('');
      this.loadTranslationLanguages(c.id);
    });
  }

  private loadTranslationLanguages(courseId: number): void {
    this.api.translationLanguages(courseId).subscribe({
      next: (list) => this.translationLanguages.set(list),
      error: () => undefined,
    });
  }

  /** Recharge le cours (après une soumission ou une publication depuis le bandeau de validation). */
  reload(): void {
    const slug = this.course()?.slug;
    if (slug) this.loadCourse(slug);
  }

  private loadCourse(slug: string): void {
    this.api.detail(slug).subscribe((course) => {
      this.course.set(course);
      this.loadCoverPreview(course);
      this.loadPreviewVideo(course);
      if (course.chapters.length > 0 && this.contentForm.controls.chapterId.value === 0) {
        this.contentForm.patchValue({ chapterId: course.chapters[0].id });
      }
      this.quizApi.courseQuizzes(course.id).subscribe({
        next: (q) => this.quizzes.set(q),
        error: () => this.quizzes.set({ controls: [], lessonTests: [], finalExam: null }),
      });
      this.selectedTranslationLang.set('');
      this.translationDraft.set(null);
      this.loadTranslationLanguages(course.id);
    });
  }

  private loadPreviewVideo(course: CourseDetail): void {
    if (!course.previewVideoUrl) {
      this.setPreviewVideo(null);
      return;
    }
    this.api.previewBlob(course.id).subscribe({
      next: (blob) => this.setPreviewVideo(URL.createObjectURL(blob)),
      error: () => this.setPreviewVideo(null),
    });
  }

  private setPreviewVideo(url: string | null): void {
    const previous = this.previewVideo();
    if (previous) URL.revokeObjectURL(previous);
    this.previewVideo.set(url);
  }

  private loadCoverPreview(course: CourseDetail): void {
    if (!course.coverImageUrl) {
      this.setCoverPreview(null);
      return;
    }
    this.api.coverBlob(course.id).subscribe({
      next: (blob) => this.setCoverPreview(URL.createObjectURL(blob)),
      error: () => this.setCoverPreview(null),
    });
  }

  private setCoverPreview(url: string | null): void {
    const previous = this.coverPreview();
    if (previous) URL.revokeObjectURL(previous);
    this.coverPreview.set(url);
  }

  private flash(text: string, isError = false): void {
    this.message.set(text);
    this.messageIsError.set(isError);
    setTimeout(() => this.message.set(null), isError ? 4000 : 2500);
  }
}
