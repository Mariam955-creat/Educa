import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';
import { Testimonial, TestimonialAudience, TestimonialSummary } from '../../core/testimonial/testimonial.models';
import { TestimonialCardComponent } from './testimonial-card.component';

/**
 * Bloc de témoignages publiés (accueil, « Écoles », inscription formateur) : titre, note moyenne facultative,
 * grille de cartes et lien vers tous les témoignages. Rien n'est affiché s'il n'y a aucun témoignage.
 */
@Component({
  selector: 'app-testimonial-list',
  imports: [RouterLink, TranslatePipe, TestimonialCardComponent],
  template: `
    @if (items().length) {
      <div class="head">
        <h2>{{ titleKey() | translate }}</h2>
        @if (summary(); as s) {
          @if (s.count && s.average !== null) {
            <p class="summary">★ {{ 'testimonial.list.summary' | translate: { average: s.average.toLocaleString(lang.current()), count: s.count } }}</p>
          }
        }
      </div>
      <div class="grid">
        @for (t of items(); track t.id) {
          <app-testimonial-card [testimonial]="t" />
        }
      </div>
      @if (showAllLink()) {
        <a class="all" routerLink="/testimonials">{{ 'testimonial.list.all' | translate }} →</a>
      }
    }
  `,
  styles: `
    :host { display: block; }
    .head { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: 0.5rem 1rem; margin-bottom: 1.25rem; }
    h2 { margin: 0; font-size: clamp(1.3rem, 2.6vw, 1.6rem); letter-spacing: -0.01em; }
    .summary { margin: 0; color: var(--muted, #6b7280); font-weight: 600; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(300px, 100%), 1fr)); gap: 1.25rem; }
    .all { display: inline-block; margin-top: 1rem; color: var(--accent, #2563eb); font-weight: 600; text-decoration: none; }
    .all:hover { text-decoration: underline; }
  `,
})
export class TestimonialListComponent {
  private readonly api = inject(TestimonialApiService);
  readonly lang = inject(LanguageService);

  readonly titleKey = input('testimonial.list.title');
  readonly audience = input<TestimonialAudience | undefined>(undefined);
  /** `true` : seulement les témoignages mis en avant, dans l'ordre choisi par l'admin. */
  readonly featured = input(false);
  readonly max = input(3);
  readonly showSummary = input(false);
  readonly showAllLink = input(true);

  readonly items = signal<Testimonial[]>([]);
  readonly summary = signal<TestimonialSummary | null>(null);

  constructor() {
    // Rechargé au changement de langue : les témoignages dans la langue de l'interface passent devant
    effect(() => {
      const lang = this.lang.current();
      this.api
        .published({ audience: this.audience(), featured: this.featured(), lang, size: this.max() })
        .subscribe({ next: (page) => this.items.set(page.content), error: () => this.items.set([]) });
    });
    effect(() => {
      if (this.showSummary()) {
        this.api.summary().subscribe({ next: (s) => this.summary.set(s), error: () => undefined });
      }
    });
  }
}
