import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { filter, map } from 'rxjs';

import { AuthService } from '../auth/auth.service';

/** Pages sans bouton : l'assistant lui-même, les quiz (pas d'aide pendant une évaluation) et les espaces de gestion. */
const HIDDEN = /^\/(assistant|quizzes|instructor|admin|cart|login|register)(\/|\?|#|$)/;

/** Bouton flottant vers l'assistant pédagogique ; depuis un cours, il ouvre la conversation de ce cours. */
@Component({
  selector: 'app-assistant-button',
  imports: [RouterLink, TranslatePipe],
  template: `
    @if (visible()) {
      <a routerLink="/assistant" [queryParams]="params()">
        <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" aria-hidden="true">
          <path d="M4 5h16v11H10l-4 4v-4H4Z" />
        </svg>
        {{ 'assistant.nav' | translate }}
      </a>
    }
  `,
  styles: `
    a { position: fixed; right: 1.25rem; bottom: 1.25rem; z-index: 30; display: inline-flex; align-items: center; gap: 0.5rem; padding: 0.7rem 1.1rem; border-radius: 999px; background: var(--accent, #2563eb); color: #fff; font-weight: 700; font-size: 0.9rem; text-decoration: none; box-shadow: 0 6px 18px rgba(31, 41, 55, 0.25); }
    a:hover { background: var(--accent-strong, #1e40af); }
    @media print { a { display: none; } }
  `,
})
export class AssistantButtonComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly url = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map((e) => e.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );

  readonly visible = computed(() => this.auth.isAuthenticated() && !HIDDEN.test(this.url()));
  readonly params = computed(() => {
    const slug = /^\/courses\/([^/?#]+)/.exec(this.url())?.[1];
    return slug ? { course: decodeURIComponent(slug) } : {};
  });
}
