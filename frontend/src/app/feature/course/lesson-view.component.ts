import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

import { ContentItem } from '../../core/courses/course.models';

/**
 * Supports d'une leçon dans le lecteur, toujours dans le même ordre : vidéo, texte, photo avec légende, document,
 * exercice (correction affichée à la demande). Seuls les supports remplis par le formateur s'affichent.
 */
@Component({
  selector: 'app-lesson-view',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './lesson-view.component.html',
  styleUrl: './lesson-view.component.scss',
})
export class LessonViewComponent implements OnChanges {
  @Input({ required: true }) lesson!: ContentItem;
  /** Vidéo et photo chargées par le lecteur (requêtes authentifiées), null tant qu'elles arrivent. */
  @Input() videoUrl: string | null = null;
  @Input() imageUrl: string | null = null;
  @Output() readonly openDocument = new EventEmitter<void>();

  readonly showSolution = signal(false);

  ngOnChanges(changes: SimpleChanges): void {
    const prev = changes['lesson']?.previousValue as ContentItem | undefined;
    if (changes['lesson'] && prev?.id !== this.lesson.id) this.showSolution.set(false);
  }

  isEmpty(): boolean {
    const l = this.lesson;
    return !l.hasVideo && !l.textBody && !l.hasImage && !l.hasFile && !l.exerciseBody;
  }
}
