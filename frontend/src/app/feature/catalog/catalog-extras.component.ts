import { TestimonialListComponent } from '../../shared/testimonial/testimonial-list.component';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../../core/auth/auth.service';
import { LanguageService } from '../../core/i18n/language.service';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { PaymentApiService, Subscription } from '../../core/payment/payment-api.service';
import { AssistantIntroComponent } from '../../shared/assistant-intro/assistant-intro.component';

/** Présentation de la plateforme sous le catalogue (page d'accueil, visiteurs) : atouts, assistant, étapes, abonnement, écoles. */
@Component({
  selector: 'app-catalog-extras',
  imports: [RouterLink, TranslatePipe, MoneyPipe, AssistantIntroComponent, TestimonialListComponent],
  template: `
    <section class="block">
      <h2>{{ 'home.featuresTitle' | translate }}</h2>
      <div class="grid">
        @for (feature of features; track feature) {
          <article class="card">
            <span class="icon" aria-hidden="true">{{ featureIcons[feature] }}</span>
            <h3>{{ 'home.features.' + feature + '.title' | translate }}</h3>
            <p>{{ 'home.features.' + feature + '.text' | translate }}</p>
          </article>
        }
      </div>
    </section>

    <section class="block">
      <app-assistant-intro />
    </section>

    <section class="block">
      <h2>{{ 'home.stepsTitle' | translate }}</h2>
      <ol class="grid steps">
        @for (step of steps; track step; let i = $index) {
          <li class="card">
            <span class="num">{{ i + 1 }}</span>
            <h3>{{ 'home.steps.' + step + '.title' | translate }}</h3>
            <p>{{ 'home.steps.' + step + '.text' | translate }}</p>
          </li>
        }
      </ol>
    </section>

    @if (!auth.isSchoolStudent()) {
      <section class="block offers">
        @if (offer(); as o) {
          <div class="offer plan">
            <span class="tag">{{ 'nav.subscription' | translate }}</span>
            <h2>{{ 'home.planTitle' | translate }}</h2>
            <p>{{ 'home.planText' | translate: { days: o.days } }}</p>
            <p class="price"><strong>{{ o.price | money: o.currency : lang.current() }}</strong> {{ 'subscription.perMonth' | translate }}</p>
            <a class="btn primary" routerLink="/subscription">{{ 'home.planCta' | translate }}</a>
          </div>
        }
        <div class="offer schools">
          <span class="tag">{{ 'nav.schools' | translate }}</span>
          <h2>{{ 'home.schoolsTitle' | translate }}</h2>
          <p>{{ 'home.schoolsText' | translate }}</p>
          <a class="btn accent" routerLink="/for-schools">{{ 'home.schoolsCta' | translate }}</a>
        </div>
      </section>
    }

    <section class="block">
      <app-testimonial-list [featured]="true" [max]="6" [showSummary]="true" />
    </section>

    <section class="block final">
      <h2>{{ 'home.finalTitle' | translate }}</h2>
      <div class="actions">
        <a class="btn primary" routerLink="/register">{{ 'home.ctaRegister' | translate }}</a>
        <a class="btn outline" routerLink="/register" [queryParams]="{ teach: 1 }">{{ 'nav.teach' | translate }}</a>
      </div>
    </section>
  `,
  styles: `
    .block { max-width: 1240px; margin: 0 auto; padding: 3rem 1rem 0; }
    h2 { margin: 0 0 1.25rem; font-size: clamp(1.3rem, 2.6vw, 1.6rem); letter-spacing: -0.01em; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(230px, 100%), 1fr)); gap: 1.25rem; margin: 0; padding: 0; list-style: none; }
    .card { padding: 1.5rem; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #ffffff); box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05); }
    .icon, .num { display: grid; place-items: center; width: 44px; height: 44px; border-radius: 12px; background: var(--accent-soft, #eff6ff); font-size: 1.35rem; }
    .num { width: 34px; height: 34px; border-radius: 50%; background: var(--accent, #2563eb); color: #fff; font-size: 1rem; font-weight: 700; }
    h3 { margin: 0.9rem 0 0.35rem; font-size: 1.05rem; }
    .card p { margin: 0; color: var(--muted, #6b7280); font-size: 0.9rem; line-height: 1.5; }
    .offers { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(360px, 100%), 1fr)); gap: 1.25rem; }
    .offer { display: flex; flex-direction: column; align-items: flex-start; gap: 0.6rem; padding: 2rem; border-radius: 12px; background: var(--surface, #ffffff); }
    .offer h2 { margin: 0.25rem 0 0; }
    .offer p { margin: 0; color: var(--muted, #6b7280); }
    .offer .btn { margin-top: auto; }
    .plan { border: 2px solid var(--warning, #f59e0b); }
    .schools { border: 2px solid var(--accent, #2563eb); }
    .tag { padding: 0.2rem 0.6rem; border-radius: 999px; background: #fef3c7; color: #92400e; font-size: 0.75rem; font-weight: 700; }
    .schools .tag { background: var(--accent-soft, #eff6ff); color: var(--accent-strong, #1e40af); }
    .price strong { color: var(--accent-strong, #1e40af); font-size: 1.8rem; font-weight: 800; }
    .final { padding-bottom: 1rem; text-align: center; }
    .actions { display: flex; flex-wrap: wrap; justify-content: center; gap: 0.75rem; }
    .btn { display: inline-block; padding: 0.75rem 1.35rem; border-radius: 8px; font-weight: 700; text-decoration: none; }
    .btn.primary { background: var(--warning, #f59e0b); color: var(--text, #1f2937); }
    .btn.accent { background: var(--accent, #2563eb); color: #fff; }
    .btn.outline { border: 1px solid var(--accent, #2563eb); color: var(--accent, #2563eb); }
    .btn { transition: transform 0.15s; }
    .btn:hover { transform: translateY(-1px); }
    .btn.outline:hover { background: var(--accent-soft, #eff6ff); }
  `,
})
export class CatalogExtrasComponent implements OnInit {
  private readonly paymentApi = inject(PaymentApiService);
  readonly lang = inject(LanguageService);
  readonly auth = inject(AuthService);

  readonly offer = signal<Subscription | null>(null);
  readonly features = ['courses', 'quiz', 'certificate', 'ai'] as const;
  readonly featureIcons: Record<string, string> = { courses: '📚', quiz: '✅', certificate: '🎓', ai: '🤖' };
  readonly steps = ['one', 'two', 'three', 'four'] as const;

  ngOnInit(): void {
    this.paymentApi.subscription().subscribe({ next: (o) => this.offer.set(o), error: () => this.offer.set(null) });
  }
}
