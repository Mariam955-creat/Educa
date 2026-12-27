import { UpperCasePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from '../auth/auth.service';
import { LanguageService } from '../i18n/language.service';

/** Pied de page : marque et langue, liens par public (apprendre, écoles, enseigner), atouts, mentions. */
@Component({
  selector: 'app-footer',
  imports: [RouterLink, TranslatePipe, UpperCasePipe],
  template: `
    <footer class="footer">
      <div class="inner">
        <section class="brand-col">
          <a class="brand" routerLink="/" [attr.title]="'nav.catalog' | translate">Omnia</a>
          <p class="tagline">{{ 'footer.tagline' | translate }}</p>
          @if (!auth.isAuthenticated()) {
            <a class="cta" routerLink="/register">{{ 'nav.register' | translate }} →</a>
          }
          <div class="langs" role="group" [attr.aria-label]="'footer.languages' | translate">
            @for (code of lang.supported; track code) {
              <button type="button" [class.active]="lang.current() === code" [attr.aria-pressed]="lang.current() === code"
                [attr.title]="'lang.' + code | translate" (click)="lang.set($any(code))">{{ code | uppercase }}</button>
            }
          </div>
        </section>

        <nav class="col" [attr.aria-label]="'footer.learn' | translate">
          <h3>{{ 'footer.learn' | translate }}</h3>
          <a routerLink="/">{{ 'nav.catalog' | translate }}</a>
          @if (!auth.isSchoolStudent()) {
            <a routerLink="/subscription">{{ 'nav.subscribe' | translate }}</a>
          }
          <a routerLink="/assistant">{{ 'footer.assistant' | translate }}</a>
          <a routerLink="/testimonials">{{ 'footer.testimonials' | translate }}</a>
          @if (auth.isAuthenticated()) {
            <a routerLink="/account/courses">{{ 'nav.dashboard' | translate }}</a>
            <a routerLink="/account/certificates">{{ 'nav.certificates' | translate }}</a>
          } @else {
            <a routerLink="/login">{{ 'nav.login' | translate }}</a>
          }
        </nav>

        <nav class="col" [attr.aria-label]="'nav.schools' | translate">
          <h3>{{ 'nav.schools' | translate }}</h3>
          @if (!auth.isSchoolStudent()) {
            <a routerLink="/for-schools">{{ 'footer.forSchools' | translate }}</a>
          }
          @if (auth.hasRole('SCHOOL_ADMIN')) {
            <a routerLink="/my-school">{{ 'school.my.nav' | translate }}</a>
          }
          @if (auth.isSchoolStudent()) {
            <a routerLink="/school-courses">{{ 'school.access.nav' | translate }}</a>
          }
          <h3 class="sub">{{ 'footer.teach' | translate }}</h3>
          @if (auth.hasAnyRole(['INSTRUCTOR', 'ADMIN'])) {
            <a routerLink="/instructor">{{ 'nav.instructor' | translate }}</a>
            @if (auth.hasRole('ADMIN')) {
              <a routerLink="/admin">{{ 'nav.admin' | translate }}</a>
            }
          } @else if (!auth.isSchoolStudent()) {
            <a routerLink="/register" [queryParams]="{ teach: 1 }">{{ 'nav.teach' | translate }}</a>
          }
        </nav>

        <section class="col">
          <h3>{{ 'footer.platform' | translate }}</h3>
          <ul class="features">
            <li>{{ 'footer.featCertificates' | translate }}</li>
            <li>{{ 'footer.featAi' | translate }}</li>
            <li>{{ 'footer.featPayment' | translate }}</li>
          </ul>
        </section>
      </div>

      <div class="bottom">
        <span>© {{ year }} Omnia. {{ 'footer.rights' | translate }}</span>
        <span>{{ 'footer.project' | translate }}</span>
        <button type="button" class="top" (click)="scrollTop()">{{ 'footer.top' | translate }} ↑</button>
      </div>
    </footer>
  `,
  styles: `
    .footer {
      position: relative;
      margin-top: 3rem;
      background: linear-gradient(180deg, #1f2937, #111827);
      color: #cbd5e1;
      font-family: inherit;
      font-size: 0.9rem;
    }
    /* Liseré bleu → jaune, rappel de la charte */
    .footer::before {
      content: '';
      position: absolute;
      inset: 0 0 auto;
      height: 4px;
      background: linear-gradient(90deg, var(--accent, #2563eb), var(--warning, #f59e0b));
    }
    .inner {
      display: grid;
      grid-template-columns: 1.5fr 1fr 1fr 1.2fr;
      gap: 2.5rem;
      max-width: 1240px;
      margin: 0 auto;
      padding: 3.25rem 1.25rem 2.25rem;
    }
    .brand { color: #fff; font-size: 1.5rem; font-weight: 800; letter-spacing: -0.01em; text-decoration: none; }
    .tagline { margin: 0.75rem 0 1.25rem; max-width: 34ch; line-height: 1.6; }
    .cta {
      display: inline-block;
      margin-bottom: 1.25rem;
      padding: 0.55rem 1.1rem;
      border-radius: 8px;
      background: var(--warning, #f59e0b);
      color: var(--text, #1f2937);
      font-weight: 700;
      text-decoration: none;
      transition: transform 0.15s;
    }
    .cta:hover { transform: translateY(-1px); }
    .langs { display: flex; width: fit-content; padding: 0.2rem; border: 1px solid #374151; border-radius: 999px; }
    .langs button {
      padding: 0.3rem 0.75rem;
      border: 0;
      border-radius: 999px;
      background: transparent;
      color: #cbd5e1;
      font: inherit;
      font-weight: 600;
      cursor: pointer;
      transition: background-color 0.15s, color 0.15s;
    }
    .langs button:hover { color: #fff; }
    .langs button.active { background: var(--accent, #2563eb); color: #fff; }
    .col { display: flex; flex-direction: column; align-items: flex-start; gap: 0.6rem; }
    h3 { position: relative; margin: 0 0 0.6rem; padding-bottom: 0.5rem; color: #fff; font-size: inherit; font-weight: 700; }
    /* Petit trait jaune sous chaque titre de colonne */
    h3::after { content: ''; position: absolute; left: 0; bottom: 0; width: 1.75rem; height: 2px; border-radius: 2px; background: var(--warning, #f59e0b); }
    h3.sub { margin-top: 1rem; }
    .col a { color: #cbd5e1; text-decoration: none; transition: color 0.15s, transform 0.15s; }
    .col a:hover { color: var(--warning, #f59e0b); transform: translateX(3px); }
    .features { display: flex; flex-direction: column; gap: 0.75rem; margin: 0; padding: 0; list-style: none; }
    .features li { display: flex; gap: 0.6rem; line-height: 1.45; }
    .features li::before {
      content: '✓';
      flex: none;
      display: grid;
      place-items: center;
      width: 1.3rem;
      height: 1.3rem;
      border-radius: 50%;
      background: rgba(16, 185, 129, 0.15);
      color: var(--success, #10b981);
      font-size: 0.75rem;
      font-weight: 700;
    }
    .bottom {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem 1.5rem;
      max-width: 1240px;
      margin: 0 auto;
      padding: 1.1rem 1.25rem;
      border-top: 1px solid #374151;
      color: #94a3b8;
    }
    .bottom span:first-child { margin-right: auto; }
    .top { padding: 0.3rem 0.8rem; border: 1px solid #374151; border-radius: 999px; background: transparent; color: #cbd5e1; font: inherit; cursor: pointer; }
    .top:hover { border-color: var(--warning, #f59e0b); color: #fff; }
    @media (max-width: 1000px) {
      .inner { grid-template-columns: 1fr 1fr; }
    }
    @media (max-width: 560px) {
      .inner { grid-template-columns: 1fr; gap: 2rem; padding-top: 2.5rem; }
      .bottom { flex-direction: column; align-items: flex-start; }
    }
  `,
})
export class FooterComponent {
  readonly auth = inject(AuthService);
  readonly lang = inject(LanguageService);
  readonly year = new Date().getFullYear();

  scrollTop(): void {
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

}
