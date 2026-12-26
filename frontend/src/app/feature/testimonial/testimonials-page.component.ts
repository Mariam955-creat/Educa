import { Component, effect, inject, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { LanguageService } from '../../core/i18n/language.service';
import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';
import { Testimonial, TestimonialAudience, TestimonialSummary } from '../../core/testimonial/testimonial.models';
import { PagerComponent } from '../../shared/pager/pager.component';
import { TestimonialCardComponent } from '../../shared/testimonial/testimonial-card.component';

const PAGE_SIZE = 12;

/** Page publique « Témoignages » : tous les témoignages publiés, filtre par profil, 12 par page. */
@Component({
  selector: 'app-testimonials-page',
  imports: [RouterLink, TranslatePipe, PagerComponent, TestimonialCardComponent],
  template: `
    <section class="page">
      <h1>{{ 'testimonial.page.title' | translate }}</h1>
      <p class="intro">{{ 'testimonial.page.intro' | translate }}</p>
      @if (summary(); as s) {
        @if (s.count && s.average !== null) {
          <p class="summary">★ {{ 'testimonial.list.summary' | translate: { average: s.average.toLocaleString(lang.current()), count: s.count } }}</p>
        }
      }

      <div class="chips" role="group" [attr.aria-label]="'testimonial.mine.audience' | translate">
        @for (a of filters; track a) {
          <button type="button" [class.active]="audience() === a" (click)="select(a)">
            {{ (a ? 'testimonial.page.filter.' + a : 'testimonial.page.filter.ALL') | translate }}
          </button>
        }
      </div>

      @if (loading()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      } @else if (items().length === 0) {
        <p class="muted">{{ 'testimonial.page.empty' | translate }}</p>
      } @else {
        <div class="grid">
          @for (t of items(); track t.id) {
            <app-testimonial-card [testimonial]="t" />
          }
        </div>
        <app-pager [page]="page()" [totalPages]="totalPages()" (pageChange)="load($event)" />
      }

      <aside class="cta">
        <p>{{ 'testimonial.page.ctaText' | translate }}</p>
        <a class="btn" [routerLink]="auth.isAuthenticated() ? '/account/testimonial' : '/register'">
          {{ (auth.isAuthenticated() ? 'testimonial.invite.cta' : 'home.ctaRegister') | translate }}
        </a>
      </aside>
    </section>
  `,
  styles: `
    .page { max-width: 1240px; margin: 0 auto; padding: 2rem 1rem 3rem; }
    h1 { margin: 0 0 0.5rem; font-size: clamp(1.5rem, 3vw, 2rem); }
    .intro { margin: 0 0 0.5rem; color: var(--muted, #6b7280); }
    .summary { margin: 0 0 1rem; font-weight: 600; }
    .chips { display: flex; flex-wrap: wrap; gap: 0.5rem; margin: 1rem 0 1.5rem; }
    .chips button { padding: 0.45rem 1rem; border: 1px solid var(--border, #dbe3ef); border-radius: 999px; background: var(--surface, #fff); color: inherit; font: inherit; font-size: 0.9rem; font-weight: 600; cursor: pointer; }
    .chips button.active { border-color: var(--accent, #2563eb); background: var(--accent, #2563eb); color: #fff; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(300px, 100%), 1fr)); gap: 1.25rem; }
    .muted { color: var(--muted, #6b7280); }
    .cta { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 1rem; margin-top: 2.5rem; padding: 1.25rem 1.5rem; border-radius: 12px; background: var(--accent-soft, #eff6ff); }
    .cta p { margin: 0; font-weight: 600; }
    .btn { padding: 0.6rem 1.1rem; border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font-weight: 600; text-decoration: none; }
  `,
})
export class TestimonialsPageComponent {
  private readonly api = inject(TestimonialApiService);
  readonly auth = inject(AuthService);
  readonly lang = inject(LanguageService);

  readonly filters: (TestimonialAudience | null)[] = [null, 'LEARNER', 'INSTRUCTOR', 'SCHOOL'];
  readonly audience = signal<TestimonialAudience | null>(null);
  readonly items = signal<Testimonial[]>([]);
  readonly summary = signal<TestimonialSummary | null>(null);
  readonly loading = signal(true);
  readonly page = signal(0);
  readonly totalPages = signal(0);

  constructor() {
    this.api.summary().subscribe({ next: (s) => this.summary.set(s), error: () => undefined });
    effect(() => {
      this.lang.current();
      untracked(() => this.load(0));
    });
  }

  select(audience: TestimonialAudience | null): void {
    this.audience.set(audience);
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.api
      .published({ audience: this.audience() ?? undefined, lang: this.lang.current(), page, size: PAGE_SIZE })
      .subscribe({
        next: (res) => {
          this.items.set(res.content);
          this.page.set(res.page);
          this.totalPages.set(res.totalPages);
          this.loading.set(false);
        },
        error: () => this.loading.set(false),
      });
  }
}
