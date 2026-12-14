import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { Enrollment } from '../../core/courses/course.models';
import { EnrollmentApiService } from '../../core/enrollments/enrollment-api.service';
import { AssistantChatComponent } from '../../shared/assistant-chat/assistant-chat.component';
import { AssistantIntroComponent } from '../../shared/assistant-intro/assistant-intro.component';

/**
 * Assistant pédagogique : une conversation générale et une par cours suivi. `?course=<slug>` ouvre celle d'un
 * cours. Un visiteur voit la présentation de l'assistant.
 */
@Component({
  selector: 'app-assistant',
  imports: [TranslatePipe, AssistantChatComponent, AssistantIntroComponent],
  templateUrl: './assistant.component.html',
  styleUrl: './assistant.component.scss',
})
export class AssistantComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly enrollmentApi = inject(EnrollmentApiService);

  readonly courses = signal<Enrollment[]>([]);
  readonly loading = signal(true);
  readonly failed = signal(false);
  /** Cours de la conversation affichée ; `null` = conversation générale. */
  readonly selected = signal<number | null>(null);
  readonly selectedTitle = computed(() => this.courses().find((c) => c.courseId === this.selected())?.courseTitle ?? null);

  ngOnInit(): void {
    if (!this.auth.isAuthenticated()) return;
    const slug = this.route.snapshot.queryParamMap.get('course');
    this.enrollmentApi.myEnrollments().subscribe({
      next: (courses) => {
        this.courses.set(courses);
        this.selected.set(courses.find((c) => c.courseSlug === slug)?.courseId ?? null);
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true); // la conversation générale reste utilisable
        this.loading.set(false);
      },
    });
  }
}
