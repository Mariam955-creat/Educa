import { Component, computed, inject, input, signal } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';
import { Testimonial } from '../../core/testimonial/testimonial.models';
import { AvatarComponent } from '../avatar/avatar.component';
import { StarRatingComponent } from '../star-rating/star-rating.component';

/** Au-delà, le texte est replié (« Lire la suite »). */
const FOLD_AT = 220;

/**
 * Carte de témoignage : étoiles, texte (replié s'il est long), auteur (avatar, nom, titre, pays, profil).
 * Si une vidéo existe, ▶ ouvre le lecteur (jamais de lecture automatique) ; le texte reste le résumé.
 */
@Component({
  selector: 'app-testimonial-card',
  imports: [TranslatePipe, AvatarComponent, StarRatingComponent],
  template: `
    @let t = testimonial();
    <figure class="card">
      <span class="quote" aria-hidden="true">“</span>
      <app-star-rating [value]="t.stars" size="small" [label]="t.stars + '/5'" />
      @if (playing()) {
        <video [src]="videoUrl()" controls preload="metadata"></video>
      }
      <blockquote [attr.lang]="t.language">
        {{ long() && !expanded() ? t.body.slice(0, fold).trimEnd() + '…' : t.body }}
      </blockquote>
      <div class="links">
        @if (long()) {
          <button type="button" class="link" (click)="expanded.set(!expanded())">
            {{ (expanded() ? 'testimonial.card.less' : 'testimonial.card.more') | translate }}
          </button>
        }
        @if (t.hasVideo && !playing()) {
          <button type="button" class="link" (click)="playing.set(true)">▶ {{ 'testimonial.card.video' | translate }}</button>
        }
      </div>
      <figcaption>
        <app-avatar [name]="t.author.fullName" [photoUrl]="t.author.photoUrl" [size]="40" />
        <span class="who">
          <strong>{{ t.author.fullName }}</strong>
          <small>{{ subtitle() }}</small>
        </span>
        <span class="badge" [attr.data-audience]="t.audience">{{ 'testimonial.audience.' + t.audience | translate }}</span>
      </figcaption>
    </figure>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .card { position: relative; display: flex; flex-direction: column; gap: 0.75rem; height: 100%; margin: 0; padding: 1.4rem; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #fff); box-shadow: 0 4px 14px rgba(15, 23, 42, 0.05); }
    .quote { position: absolute; top: 0.2rem; right: 1rem; color: var(--accent-soft, #dbeafe); font-family: Georgia, serif; font-size: 4.5rem; line-height: 1; }
    blockquote { flex: 1; margin: 0; color: var(--text, #1f2937); font-size: 0.95rem; line-height: 1.55; white-space: pre-line; overflow-wrap: anywhere; }
    .links { display: flex; flex-wrap: wrap; gap: 1rem; }
    .links:empty { display: none; }
    .link { padding: 0; border: 0; background: none; color: var(--accent, #2563eb); font: inherit; font-size: 0.85rem; font-weight: 600; cursor: pointer; }
    video { width: 100%; max-height: 260px; border-radius: 8px; background: #000; }
    figcaption { display: flex; align-items: center; gap: 0.7rem; padding-top: 0.75rem; border-top: 1px solid var(--border, #dbe3ef); }
    .who { display: flex; flex: 1; flex-direction: column; min-width: 0; }
    .who strong, .who small { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .who small { color: var(--muted, #6b7280); font-size: 0.8rem; }
    .badge { padding: 0.15rem 0.55rem; border-radius: 999px; background: var(--accent-soft, #eff6ff); color: var(--accent, #2563eb); font-size: 0.72rem; font-weight: 700; white-space: nowrap; }
    .badge[data-audience='INSTRUCTOR'] { background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .badge[data-audience='SCHOOL'] { background: var(--warning-soft, #fef3c7); color: #92400e; }
  `,
})
export class TestimonialCardComponent {
  private readonly api = inject(TestimonialApiService);
  readonly testimonial = input.required<Testimonial>();

  readonly fold = FOLD_AT;
  readonly expanded = signal(false);
  readonly playing = signal(false);
  readonly long = computed(() => this.testimonial().body.length > FOLD_AT);
  readonly videoUrl = computed(() => this.api.videoUrl(this.testimonial().id));
  /** Titre (ou nom de l'école) et pays. */
  readonly subtitle = computed(() => {
    const a = this.testimonial().author;
    return [a.schoolName ?? a.headline, a.country].filter(Boolean).join(' · ');
  });
}
