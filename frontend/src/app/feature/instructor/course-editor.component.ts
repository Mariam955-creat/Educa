import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable, switchMap } from 'rxjs';

import { CourseApiService } from '../../core/courses/course-api.service';
import { ChapterItem, ContentItem, ContentType, CourseDetail } from '../../core/courses/course.models';
import { CourseLanguage, LanguageApiService } from '../../core/language/language-api.service';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { CourseQuizzes, QuizRef } from '../../core/quiz/quiz.models';
import { CourseFormSubmit, CourseInfoFormComponent } from './course-info-form.component';
import { CourseReviewBannerComponent } from './course-review-banner.component';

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

@Component({
  selector: 'app-course-editor',
  imports: [FormsModule, ReactiveFormsModule, RouterLink, TranslatePipe, CourseInfoFormComponent, CourseReviewBannerComponent],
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
  readonly pickedFile = signal<File | null>(null);
  /** Modification du plan (ajout, déplacement…) en cours. */
  readonly busy = signal(false);
  readonly editingChapter = signal<number | null>(null);
  readonly editingContent = signal<number | null>(null);
  readonly editFile = signal<File | null>(null);

  readonly translationLanguages = signal<string[]>([]);
  readonly selectedTranslationLang = signal('');
  readonly translationDraft = signal<TranslationDraft | null>(null);
  readonly translationLoading = signal(false);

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
  });

  readonly editForm = this.fb.nonNullable.group({ title: ['', [Validators.required]], textBody: [''] });

  readonly contentForm = this.fb.nonNullable.group({
    chapterId: [0, [Validators.required, Validators.min(1)]],
    type: ['TEXT' as ContentType, [Validators.required]],
    title: ['', [Validators.required]],
    textBody: [''],
  });

  ngOnInit(): void {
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
          void this.router.navigate(['/instructor/courses', summary.slug, 'edit']);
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
    const { title } = this.chapterForm.getRawValue();
    this.run(this.api.addChapter(c.id, { title, position: this.nextPosition(c.chapters) }), () => {
      this.chapterForm.reset();
    });
  }

  deleteChapter(chapterId: number): void {
    if (!confirm(this.translate.instant('courseEditor.confirmDeleteChapter'))) return;
    this.run(this.api.deleteChapter(chapterId));
  }

  /** Ouvre la modification d'un chapitre ; un seul élément à la fois. */
  editChapter(chapter: ChapterItem): void {
    this.cancelEdit();
    this.editingChapter.set(chapter.id);
    this.editForm.setValue({ title: chapter.title, textBody: '' });
  }

  editContent(content: ContentItem): void {
    this.cancelEdit();
    this.editingContent.set(content.id);
    this.editForm.setValue({ title: content.title, textBody: content.textBody ?? '' });
  }

  cancelEdit(): void {
    this.editingChapter.set(null);
    this.editingContent.set(null);
    this.editFile.set(null);
  }

  saveChapter(chapter: ChapterItem): void {
    const title = this.editForm.getRawValue().title.trim();
    if (!title) return;
    this.run(this.api.updateChapter(chapter.id, { title, position: chapter.position }), () => this.cancelEdit());
  }

  saveContent(content: ContentItem): void {
    const { title, textBody } = this.editForm.getRawValue();
    if (!title.trim()) return;
    const file = this.editFile();
    const update$ = this.api.updateContent(content.id, {
      type: content.type,
      title: title.trim(),
      position: content.position,
      textBody: content.type === 'TEXT' ? textBody : undefined,
    });
    const request$: Observable<unknown> =
      file && content.type !== 'TEXT' ? update$.pipe(switchMap(() => this.api.uploadFile(content.id, file))) : update$;
    this.run(request$, () => this.cancelEdit());
  }

  onEditFilePicked(event: Event): void {
    this.editFile.set((event.target as HTMLInputElement).files?.[0] ?? null);
  }

  /** Échange un chapitre avec son voisin (`step` : -1 monter, 1 descendre). */
  moveChapter(index: number, step: number): void {
    const c = this.course();
    const ids = c && this.moved(c.chapters, index, step);
    if (ids) this.run(this.api.reorderChapters(c.id, ids));
  }

  moveContent(chapter: ChapterItem, index: number, step: number): void {
    const ids = this.moved(chapter.contents, index, step);
    if (ids) this.run(this.api.reorderContents(chapter.id, ids));
  }

  onFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.pickedFile.set(input.files?.[0] ?? null);
  }

  addContent(): void {
    const c = this.course();
    if (!c || this.contentForm.invalid) {
      this.contentForm.markAllAsTouched();
      return;
    }
    const value = this.contentForm.getRawValue();
    const chapter = c.chapters.find((ch) => ch.id === Number(value.chapterId));
    const file = this.pickedFile();
    const add$ = this.api.addContent(value.chapterId, {
      type: value.type,
      title: value.title,
      position: this.nextPosition(chapter?.contents ?? []),
      textBody: value.type === 'TEXT' ? value.textBody : undefined,
    });
    const request$: Observable<unknown> =
      file && value.type !== 'TEXT'
        ? add$.pipe(switchMap((content) => this.api.uploadFile(content.id, file)))
        : add$;
    this.run(request$, () => {
      this.contentForm.patchValue({ title: '', textBody: '' });
      this.pickedFile.set(null);
    });
  }

  deleteContent(contentId: number): void {
    this.run(this.api.deleteContent(contentId));
  }

  /**
   * Exécute une modification du plan puis recharge le cours, aussi en cas d'erreur (un contenu peut être créé
   * alors que son fichier est refusé). Une seule à la fois : deux déplacements simultanés se marcheraient dessus.
   */
  private run(request$: Observable<unknown>, done?: () => void): void {
    const slug = this.course()?.slug;
    if (!slug || this.busy()) return;
    this.busy.set(true);
    request$.subscribe({
      next: () => {
        done?.();
        this.busy.set(false);
        this.loadCourse(slug);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.flash(err.error?.message ?? this.translate.instant('courseEditor.saveError'), true);
        this.loadCourse(slug);
      },
    });
  }

  private nextPosition(items: { position: number }[]): number {
    return Math.max(0, ...items.map((i) => i.position)) + 1;
  }

  private moved(items: { id: number }[], index: number, step: number): number[] | null {
    const target = index + step;
    if (target < 0 || target >= items.length) return null;
    const ids = items.map((i) => i.id);
    [ids[index], ids[target]] = [ids[target], ids[index]];
    return ids;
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
        error: () => this.quizzes.set({ controls: [], finalExam: null }),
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
