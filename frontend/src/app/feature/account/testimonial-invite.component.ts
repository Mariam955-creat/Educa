import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';

const DISMISS_KEY = 'educa.testimonialInviteDismissed';

/** Bandeau « Partagez votre expérience » : compte éligible sans témoignage, tant qu'il ne l'a pas masqué. */
@Component({
  selector: 'app-testimonial-invite',
  imports: [RouterLink, TranslatePipe],
  template: `
    @if (visible()) {
      <aside class="invite" role="note">
        <span class="icon" aria-hidden="true">💬</span>
        <div class="text">
          <strong>{{ 'testimonial.invite.title' | translate }}</strong>
          <span>{{ 'testimonial.invite.text' | translate }}</span>
        </div>
        <a class="cta" routerLink="/account/testimonial">{{ 'testimonial.invite.cta' | translate }}</a>
        <button type="button" class="close" (click)="dismiss()" [attr.aria-label]="'testimonial.invite.dismiss' | translate">✕</button>
      </aside>
    }
  `,
  styles: `
    .invite { display: flex; align-items: center; gap: 0.85rem; margin: 0 0 1.25rem; padding: 0.9rem 1rem; border: 1px solid var(--accent-soft-border, #bfdbfe); border-radius: 12px; background: var(--accent-soft, #eff6ff); }
    .icon { font-size: 1.5rem; }
    .text { display: flex; flex: 1; flex-direction: column; gap: 0.15rem; font-size: 0.9rem; }
    .cta { padding: 0.5rem 0.9rem; border-radius: 8px; background: var(--accent, #2563eb); color: #fff; font-size: 0.85rem; font-weight: 600; text-decoration: none; white-space: nowrap; }
    .close { border: 0; background: transparent; color: var(--muted); font-size: 1rem; cursor: pointer; }
    @media (max-width: 560px) { .invite { flex-wrap: wrap; } .text { flex-basis: calc(100% - 4rem); } }
  `,
})
export class TestimonialInviteComponent implements OnInit {
  private readonly api = inject(TestimonialApiService);
  readonly visible = signal(false);

  ngOnInit(): void {
    if (localStorage.getItem(DISMISS_KEY)) return;
    this.api.mine().subscribe({
      next: (s) => this.visible.set(s.allowedAudiences.length > 0 && !s.testimonial),
      error: () => undefined,
    });
  }

  dismiss(): void {
    localStorage.setItem(DISMISS_KEY, '1');
    this.visible.set(false);
  }
}
