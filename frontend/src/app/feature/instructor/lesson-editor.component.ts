import { Component, EventEmitter, Input, OnChanges, Output, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { CourseApiService } from '../../core/courses/course-api.service';
import { ContentItem, LessonFile } from '../../core/courses/course.models';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { QuizRef } from '../../core/quiz/quiz.models';

type Slot = 'video' | 'text' | 'image' | 'document' | 'exercise';

/**
 * Édition d'une leçon : supports facultatifs (texte, vidéo, photo + légende, document, exercice + correction)
 * et test de la leçon. Le formateur remplit ce qu'il veut ; l'apprenant ne voit que ce qui est rempli.
 */
@Component({
  selector: 'app-lesson-editor',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, TranslatePipe],
  templateUrl: './lesson-editor.component.html',
  styleUrl: './lesson-editor.component.scss',
})
export class LessonEditorComponent implements OnChanges {
  private readonly api = inject(CourseApiService);
  private readonly quizApi = inject(QuizApiService);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly fb = inject(FormBuilder);

  @Input({ required: true }) lesson!: ContentItem;
  @Input() test: QuizRef | undefined;
  /** La leçon a changé côté serveur : le parent recharge le cours. */
  @Output() readonly changed = new EventEmitter<void>();
  @Output() readonly closed = new EventEmitter<void>();

  readonly busy = signal<LessonFile | 'save' | null>(null);
  readonly error = signal<string | null>(null);
  readonly saved = signal(false);
  /** Supports affichés : ceux qui sont remplis, plus ceux que le formateur vient d'ajouter. */
  readonly shown = signal<Set<Slot>>(new Set());
  private lessonId: number | null = null;

  /** Ordre d'affichage chez l'apprenant. */
  readonly slots: { key: Slot; icon: string; accept?: string }[] = [
    { key: 'video', icon: '🎬', accept: 'video/mp4,video/webm,video/ogg,video/quicktime' },
    { key: 'text', icon: '📝' },
    { key: 'image', icon: '🖼️', accept: 'image/png,image/jpeg,image/webp,image/gif' },
    { key: 'document', icon: '📄', accept: '.pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.odt,.odp,.ods,.txt,.zip' },
    { key: 'exercise', icon: '✏️' },
  ];

  readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(200)]],
    position: [1, [Validators.required, Validators.min(1)]],
    textBody: [''],
    imageCaption: ['', [Validators.maxLength(300)]],
    exerciseBody: [''],
    exerciseSolution: [''],
  });

  ngOnChanges(): void {
    const sameLesson = this.lessonId === this.lesson.id;
    this.lessonId = this.lesson.id;
    const filled = new Set<Slot>(this.slots.map((s) => s.key).filter((k) => this.isFilled(k)));
    this.shown.set(sameLesson ? new Set([...this.shown(), ...filled]) : filled);
    // Après l'envoi d'un fichier, le parent recharge la leçon : on garde ce qui est en cours de saisie
    if (sameLesson && this.form.dirty) {
      return;
    }
    this.form.reset({
      title: this.lesson.title,
      position: this.lesson.position,
      textBody: this.lesson.textBody ?? '',
      imageCaption: this.lesson.imageCaption ?? '',
      exerciseBody: this.lesson.exerciseBody ?? '',
      exerciseSolution: this.lesson.exerciseSolution ?? '',
    });
    this.error.set(null);
  }

  isShown(slot: Slot): boolean {
    return this.shown().has(slot);
  }

  show(slot: Slot): void {
    this.shown.update((set) => new Set(set).add(slot));
  }

  /** Retire un support : vide ses champs (à enregistrer) ou supprime son fichier. */
  hide(slot: Slot): void {
    const c = this.form.controls;
    if (slot === 'text') {
      c.textBody.setValue('');
      c.textBody.markAsDirty();
    } else if (slot === 'exercise') {
      c.exerciseBody.setValue('');
      c.exerciseSolution.setValue('');
      c.exerciseBody.markAsDirty();
    } else {
      if (slot === 'image' && c.imageCaption.value) {
        c.imageCaption.setValue('');
        c.imageCaption.markAsDirty();
      }
      if (this.isFilled(slot)) {
        this.remove(slot);
      }
    }
    this.shown.update((set) => {
      const next = new Set(set);
      next.delete(slot);
      return next;
    });
  }

  fileName(slot: Slot): string | null {
    const l = this.lesson;
    if (slot === 'video') return l.hasVideo ? (l.videoName ?? '✓') : null;
    if (slot === 'image') return l.hasImage ? this.translate.instant('lessonEditor.imageSet') : null;
    if (slot === 'document') return l.hasFile ? (l.fileName ?? '✓') : null;
    return null;
  }

  private isFilled(slot: Slot): boolean {
    const l = this.lesson;
    switch (slot) {
      case 'video': return l.hasVideo;
      case 'text': return !!l.textBody;
      case 'image': return l.hasImage;
      case 'document': return l.hasFile;
      case 'exercise': return !!l.exerciseBody;
    }
  }

  /** Aucun support rempli : le cours ne pourra pas être soumis tant que la leçon reste vide. */
  isEmpty(): boolean {
    const l = this.lesson;
    return !l.textBody && !l.hasVideo && !l.hasImage && !l.hasFile && !l.exerciseBody;
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set('save');
    this.api.updateContent(this.lesson.id, this.form.getRawValue()).subscribe({
      next: () => {
        this.busy.set(null);
        this.saved.set(true);
        this.form.markAsPristine();
        setTimeout(() => this.saved.set(false), 2500);
        this.changed.emit();
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  pick(slot: LessonFile, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    this.busy.set(slot);
    this.api.uploadLessonFile(this.lesson.id, slot, file).subscribe({
      next: () => this.done(),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  remove(slot: LessonFile): void {
    this.busy.set(slot);
    this.api.removeLessonFile(this.lesson.id, slot).subscribe({
      next: () => this.done(),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  createTest(): void {
    const title = this.translate.instant('lessonEditor.testTitle', { title: this.lesson.title });
    this.quizApi.createLessonTest(this.lesson.id, title).subscribe({
      next: (q) => void this.router.navigate(['/instructor/quizzes', q.id, 'edit']),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private done(): void {
    this.busy.set(null);
    this.error.set(null);
    this.changed.emit();
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(null);
    const status = err.status === 413 ? 'tooLarge' : err.status === 415 ? 'badType' : null;
    this.error.set(
      status ? this.translate.instant('lessonEditor.' + status) : (err.error?.message ?? this.translate.instant('lessonEditor.error')),
    );
  }
}
