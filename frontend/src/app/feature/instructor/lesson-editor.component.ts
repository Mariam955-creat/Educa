import { Component, EventEmitter, Input, OnChanges, Output, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { CourseApiService } from '../../core/courses/course-api.service';
import { ContentItem, LessonFile } from '../../core/courses/course.models';
import { QuizApiService } from '../../core/quiz/quiz-api.service';
import { QuizRef } from '../../core/quiz/quiz.models';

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

  readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(200)]],
    position: [1, [Validators.required, Validators.min(1)]],
    textBody: [''],
    imageCaption: ['', [Validators.maxLength(300)]],
    exerciseBody: [''],
    exerciseSolution: [''],
  });

  ngOnChanges(): void {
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
