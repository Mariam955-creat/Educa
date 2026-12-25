import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { CourseApiService } from '../../core/courses/course-api.service';
import { CourseSummary } from '../../core/courses/course.models';
import { LanguageService } from '../../core/i18n/language.service';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { PaymentApiService, Subscription } from '../../core/payment/payment-api.service';
import { AssistantIntroComponent } from '../../shared/assistant-intro/assistant-intro.component';
import { CourseCardComponent } from '../../shared/course-card/course-card.component';

/** Cours montrés sur l'accueil : deux rangées de quatre sur grand écran. */
const PREVIEW_SIZE = 8;

/** Page d'accueil publique : présentation de la plateforme et aperçu du catalogue. */
@Component({
  selector: 'app-home',
  imports: [RouterLink, TranslatePipe, MoneyPipe, AssistantIntroComponent, CourseCardComponent],
  templateUrl: './home.component.html',
  styleUrl: './home.component.scss',
})
export class HomeComponent implements OnInit {
  private readonly api = inject(CourseApiService);
  private readonly paymentApi = inject(PaymentApiService);
  private readonly router = inject(Router);
  readonly lang = inject(LanguageService);

  readonly courses = signal<CourseSummary[]>([]);
  readonly offer = signal<Subscription | null>(null);
  readonly features = ['courses', 'quiz', 'certificate', 'ai'] as const;
  readonly featureIcons: Record<string, string> = { courses: '📚', quiz: '✅', certificate: '🎓', ai: '🤖' };
  readonly steps = ['one', 'two', 'three', 'four'] as const;

  /** Ouvre le catalogue filtré sur le texte saisi (tout le catalogue si le champ est vide). */
  search(event: Event, text: string): void {
    event.preventDefault();
    const q = text.trim();
    this.router.navigate(['/catalog'], { queryParams: q ? { q } : {} });
  }

  ngOnInit(): void {
    // L'aperçu est facultatif : en cas d'erreur, la section reste simplement masquée
    this.api.catalog().subscribe({
      next: (page) => this.courses.set(page.content.slice(0, PREVIEW_SIZE)),
      error: () => this.courses.set([]),
    });
    this.paymentApi.subscription().subscribe({
      next: (offer) => this.offer.set(offer),
      error: () => this.offer.set(null),
    });
  }
}
