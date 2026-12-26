import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';
import { MyTestimonialState, TestimonialAudience } from '../../core/testimonial/testimonial.models';
import { StarRatingComponent } from '../../shared/star-rating/star-rating.component';

const MIN_LENGTH = 30;
const MAX_LENGTH = 600;
const MAX_VIDEO_BYTES = 50 * 1024 * 1024;

/**
 * « Mon témoignage » : dépôt, modification (repasse en attente de relecture), vidéo facultative, retrait.
 * Un compte pas encore éligible voit ce qu'il lui manque pour témoigner.
 */
@Component({
  selector: 'app-my-testimonial',
  imports: [FormsModule, RouterLink, TranslatePipe, StarRatingComponent],
  template: `
    <section class="page">
      <h1>{{ 'testimonial.mine.title' | translate }}</h1>
      <p class="muted">{{ 'testimonial.mine.intro' | translate }}</p>

      @if (message(); as m) {
        <p class="flash" role="status" [class.error]="m.error">{{ m.text }}</p>
      }

      @if (state(); as s) {
        @if (!s.allowedAudiences.length) {
          <div class="card">
            <p>{{ 'testimonial.mine.notEligible' | translate }}</p>
            <ul class="muted">
              <li>{{ 'testimonial.mine.ruleLearner' | translate }}</li>
              <li>{{ 'testimonial.mine.ruleInstructor' | translate }}</li>
              <li>{{ 'testimonial.mine.ruleSchool' | translate }}</li>
            </ul>
            <a routerLink="/">{{ 'testimonial.mine.browse' | translate }} →</a>
          </div>
        } @else {
          @if (s.testimonial; as t) {
            <p class="status" [attr.data-status]="t.status">
              {{ 'testimonial.status.' + t.status | translate }}
            </p>
            @if (t.status === 'REJECTED' && t.rejectionReason) {
              <p class="reason"><strong>{{ 'testimonial.mine.reason' | translate }} :</strong> {{ t.rejectionReason }}</p>
            }
          }

          <form class="card" (ngSubmit)="save()">
            @if (s.allowedAudiences.length > 1) {
              <label>
                {{ 'testimonial.mine.audience' | translate }}
                <select name="audience" [(ngModel)]="audience">
                  @for (a of s.allowedAudiences; track a) {
                    <option [value]="a">{{ 'testimonial.audience.' + a | translate }}</option>
                  }
                </select>
              </label>
            } @else {
              <p class="muted">{{ 'testimonial.mine.as' | translate: { audience: ('testimonial.audience.' + audience | translate) } }}</p>
            }

            <div class="field">
              <span>{{ 'testimonial.mine.stars' | translate }}</span>
              <app-star-rating [value]="stars()" [editable]="true" (rate)="stars.set($event)"
                               [label]="'testimonial.mine.stars' | translate" />
            </div>

            <label>
              {{ 'testimonial.mine.body' | translate }}
              <textarea name="body" rows="6" [maxlength]="max" [(ngModel)]="body"
                        [placeholder]="'testimonial.mine.placeholder' | translate"></textarea>
              <small class="muted counter" [class.bad]="tooShort()">{{ body.trim().length }} / {{ max }}
                @if (tooShort()) { · {{ 'testimonial.mine.min' | translate: { min: min } }} }
              </small>
            </label>

            <label>
              {{ 'testimonial.mine.language' | translate }}
              <select name="language" [(ngModel)]="language">
                @for (l of languages; track l) {
                  <option [value]="l">{{ 'lang.' + l | translate }}</option>
                }
              </select>
            </label>

            <label class="check">
              <input type="checkbox" name="consent" [(ngModel)]="consent" />
              <span>{{ 'testimonial.mine.consent' | translate }}</span>
            </label>

            @if (s.testimonial) {
              <p class="muted small">{{ 'testimonial.mine.editHint' | translate }}</p>
            }
            <div class="actions">
              @if (s.testimonial) {
                <button type="button" class="danger" [disabled]="busy()" (click)="remove()">{{ 'testimonial.mine.delete' | translate }}</button>
              }
              <button type="submit" class="primary" [disabled]="!canSave()">
                {{ (s.testimonial ? 'testimonial.mine.update' : 'testimonial.mine.submit') | translate }}
              </button>
            </div>
          </form>

          @if (s.testimonial; as t) {
            <h2>{{ 'testimonial.mine.video' | translate }}</h2>
            <div class="card">
              <p class="muted small">{{ 'testimonial.mine.videoHint' | translate }}</p>
              @if (videoUrl(); as url) {
                <video [src]="url" controls preload="metadata"></video>
              }
              <div class="actions">
                @if (t.hasVideo) {
                  <button type="button" class="danger" [disabled]="busy()" (click)="removeVideo()">{{ 'testimonial.mine.removeVideo' | translate }}</button>
                }
                <label class="upload" [class.disabled]="busy()">
                  <input type="file" accept="video/mp4,video/webm" [disabled]="busy()" (change)="uploadVideo($any($event.target))" />
                  {{ (t.hasVideo ? 'testimonial.mine.replaceVideo' : 'testimonial.mine.addVideo') | translate }}
                </label>
              </div>
            </div>
          }
        }
      } @else {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
  styles: `
    .status { display: inline-block; margin: 0 0 1rem; padding: 0.25rem 0.75rem; border-radius: 999px; font-size: 0.85rem; font-weight: 700; background: var(--warning-soft, #fef3c7); color: #92400e; }
    .status[data-status='APPROVED'] { background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .status[data-status='REJECTED'] { background: #fef2f2; color: var(--danger, #b91c1c); }
    .reason { margin: 0 0 1rem; padding: 0.6rem 0.75rem; border-radius: 8px; background: #fef2f2; color: var(--danger, #b91c1c); font-size: 0.9rem; }
    .field { display: flex; flex-direction: column; gap: 0.35rem; font-size: 0.85rem; font-weight: 600; }
    textarea { padding: 0.6rem 0.75rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; font-weight: 400; resize: vertical; }
    .counter { align-self: flex-end; font-weight: 400; }
    .counter.bad { color: var(--danger, #b91c1c); }
    .check { flex-direction: row; align-items: flex-start; gap: 0.5rem; font-weight: 400; }
    .small { margin: 0; font-size: 0.85rem; }
    .actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: 0.5rem; }
    .actions button, .upload { padding: 0.55rem 1rem; border: 1px solid var(--border); border-radius: 8px; background: transparent; color: inherit; font: inherit; font-size: 0.9rem; font-weight: 600; cursor: pointer; }
    .actions .primary, .upload { border-color: var(--accent, #2563eb); background: var(--accent, #2563eb); color: #fff; }
    .actions .danger { border-color: #fecaca; color: var(--danger, #b91c1c); }
    .actions button:disabled, .upload.disabled { opacity: 0.5; cursor: not-allowed; }
    .upload { flex-direction: row; }
    .upload input { display: none; }
    video { width: 100%; max-height: 360px; margin-bottom: 0.75rem; border-radius: 8px; background: #000; }
  `,
})
export class MyTestimonialComponent implements OnInit, OnDestroy {
  private readonly api = inject(TestimonialApiService);
  private readonly translate = inject(TranslateService);
  private readonly lang = inject(LanguageService);

  readonly min = MIN_LENGTH;
  readonly max = MAX_LENGTH;
  readonly languages = ['fr', 'en', 'de', 'nl'];

  readonly state = signal<MyTestimonialState | null>(null);
  readonly busy = signal(false);
  readonly message = signal<{ text: string; error: boolean } | null>(null);
  /** Vidéo du témoignage, lue avec authentification (il n'est pas forcément publié). */
  readonly videoUrl = signal<string | null>(null);

  audience: TestimonialAudience = 'LEARNER';
  body = '';
  readonly stars = signal(0);
  language = 'fr';
  consent = false;

  readonly tooShort = () => this.body.trim().length > 0 && this.body.trim().length < MIN_LENGTH;
  readonly canSave = () =>
    !this.busy() && this.consent && this.stars() > 0 && this.body.trim().length >= MIN_LENGTH;

  ngOnInit(): void {
    this.language = this.lang.current();
    this.api.mine().subscribe({
      next: (s) => this.apply(s),
      error: () => this.flash('testimonial.mine.loadError', true),
    });
  }

  ngOnDestroy(): void {
    this.revokeVideo();
  }

  save(): void {
    if (!this.canSave()) return;
    this.busy.set(true);
    const request = { audience: this.audience, body: this.body.trim(), stars: this.stars(), language: this.language, consent: true };
    this.api.save(request).subscribe({
      next: (s) => {
        this.apply(s);
        this.flash('testimonial.mine.saved', false);
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  remove(): void {
    if (!confirm(this.translate.instant('testimonial.mine.confirmDelete'))) return;
    this.busy.set(true);
    this.api.remove().subscribe({
      next: () => {
        const s = this.state();
        this.apply({ allowedAudiences: s?.allowedAudiences ?? [], testimonial: null });
        this.flash('testimonial.mine.deleted', false);
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  uploadVideo(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (file.size > MAX_VIDEO_BYTES) {
      this.flash('testimonial.mine.videoTooBig', true);
      return;
    }
    this.busy.set(true);
    this.api.uploadVideo(file).subscribe({
      next: (s) => {
        this.apply(s);
        this.flash('testimonial.mine.videoSaved', false);
      },
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  removeVideo(): void {
    this.busy.set(true);
    this.api.removeVideo().subscribe({
      next: (s) => this.apply(s),
      error: (err: HttpErrorResponse) => this.fail(err),
    });
  }

  private apply(s: MyTestimonialState): void {
    this.busy.set(false);
    this.state.set(s);
    const t = s.testimonial;
    this.audience = t?.audience ?? s.allowedAudiences[0] ?? 'LEARNER';
    this.body = t?.body ?? this.body;
    this.stars.set(t?.stars ?? this.stars());
    this.language = t?.language ?? this.language;
    this.consent = !!t;
    this.loadVideo(t?.hasVideo ? t.id : null);
  }

  private loadVideo(id: number | null): void {
    this.revokeVideo();
    if (id === null) return;
    this.api.videoBlob(id).subscribe({
      next: (blob) => this.videoUrl.set(URL.createObjectURL(blob)),
      error: () => undefined,
    });
  }

  private revokeVideo(): void {
    const url = this.videoUrl();
    if (url) URL.revokeObjectURL(url);
    this.videoUrl.set(null);
  }

  private fail(err: HttpErrorResponse): void {
    this.busy.set(false);
    this.message.set({ text: err.error?.message ?? this.translate.instant('testimonial.mine.error'), error: true });
  }

  private flash(key: string, error: boolean): void {
    this.message.set({ text: this.translate.instant(key), error });
    setTimeout(() => this.message.set(null), 4000);
  }
}
