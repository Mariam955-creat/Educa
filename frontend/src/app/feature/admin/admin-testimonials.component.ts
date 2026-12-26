import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { TestimonialApiService } from '../../core/testimonial/testimonial-api.service';
import { AdminTestimonial, TestimonialAudience, TestimonialStatus } from '../../core/testimonial/testimonial.models';
import { PagerComponent } from '../../shared/pager/pager.component';
import { StarRatingComponent } from '../../shared/star-rating/star-rating.component';
import { ModerationCountService } from './moderation-count.service';

const PAGE_SIZE = 20;

/**
 * Modération des témoignages : à relire, publiés, refusés. Publier ; refuser ou retirer avec un motif (l'auteur est
 * prévenu) ; mettre en avant et ordonner les publiés ; supprimer. La vidéo se charge à la demande.
 */
@Component({
  selector: 'app-admin-testimonials',
  imports: [TranslatePipe, LocalDatePipe, PagerComponent, StarRatingComponent],
  template: `
    <section class="page">
      <div class="head">
        <div>
          <h1>{{ 'admin.nav.testimonials' | translate }}</h1>
          <p class="subtitle">{{ 'admin.testimonials.pendingCount' | translate: { count: count.testimonials() } }}</p>
        </div>
      </div>

      @if (message(); as m) {
        <p class="flash" [class.ok-flash]="!m.error">{{ m.text }}</p>
      }

      <div class="toolbar">
        <div class="chips">
          @for (s of statuses; track s) {
            <button type="button" [class.active]="status() === s" (click)="showStatus(s)">
              {{ 'testimonial.status.' + s | translate }}
              @if (s === 'PENDING' && count.testimonials()) {
                <span class="count">{{ count.testimonials() }}</span>
              }
            </button>
          }
        </div>
        <select [value]="audience() ?? ''" (change)="showAudience($any($event.target).value)"
                [attr.aria-label]="'testimonial.mine.audience' | translate">
          <option value="">{{ 'admin.testimonials.allAudiences' | translate }}</option>
          @for (a of audiences; track a) {
            <option [value]="a">{{ 'testimonial.audience.' + a | translate }}</option>
          }
        </select>
      </div>

      @if (loading()) {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      } @else if (items().length === 0) {
        <p class="muted">{{ 'admin.testimonials.empty' | translate }}</p>
      } @else {
        <div class="cards">
          @for (t of items(); track t.id) {
            <article class="item">
              <div class="who">
                <span class="avatar" aria-hidden="true">{{ t.author.fullName.charAt(0) }}</span>
                <div>
                  <strong>{{ t.author.fullName }}</strong>
                  <small>{{ 'testimonial.audience.' + t.audience | translate }}{{ t.author.schoolName ? ' · ' + t.author.schoolName : '' }} · {{ t.language.toUpperCase() }}</small>
                </div>
                @if (t.featured) {
                  <span class="tag">★ {{ 'admin.testimonials.featured' | translate }} #{{ t.position }}</span>
                }
              </div>
              <app-star-rating [value]="t.stars" size="small" [label]="t.stars + '/5'" />
              <p class="body">{{ t.body }}</p>

              @if (t.hasVideo) {
                @if (videos()[t.id]; as url) {
                  <video [src]="url" controls preload="metadata"></video>
                } @else {
                  <button type="button" class="link" (click)="loadVideo(t)">▶ {{ 'admin.testimonials.watch' | translate }}</button>
                }
              }
              @if (t.status === 'REJECTED' && t.rejectionReason) {
                <p class="reason"><strong>{{ 'testimonial.mine.reason' | translate }} :</strong> {{ t.rejectionReason }}</p>
              }
              <p class="date">{{ 'admin.testimonials.updated' | translate: { date: (t.updatedAt | localDate: 'long' : lang.current()) } }}</p>

              @if (rejecting() === t.id) {
                <label class="reject-box">
                  {{ 'admin.requests.reasonLabel' | translate }}
                  <textarea rows="3" maxlength="500" [value]="reason()" (input)="reason.set($any($event.target).value)"></textarea>
                </label>
                <div class="decision">
                  <button type="button" (click)="rejecting.set(null)">{{ 'trash.cancel' | translate }}</button>
                  <button type="button" class="danger" [disabled]="!reason().trim() || busy()" (click)="reject(t)">
                    {{ 'admin.requests.confirmReject' | translate }}
                  </button>
                </div>
              } @else {
                @if (t.status === 'APPROVED') {
                  <div class="feature">
                    <label class="check">
                      <input type="checkbox" [checked]="t.featured" [disabled]="busy()" (change)="update(t, { featured: $any($event.target).checked })" />
                      {{ 'admin.testimonials.feature' | translate }}
                    </label>
                    @if (t.featured) {
                      <label class="pos">
                        {{ 'admin.testimonials.position' | translate }}
                        <input type="number" min="0" max="10000" [value]="t.position" [disabled]="busy()"
                               (change)="update(t, { position: +$any($event.target).value })" />
                      </label>
                    }
                  </div>
                }
                <div class="decision">
                  @if (t.status === 'PENDING') {
                    <button type="button" class="danger" [disabled]="busy()" (click)="startReject(t)">{{ 'admin.requests.reject' | translate }}</button>
                    <button type="button" class="approve" [disabled]="busy()" (click)="approve(t)">✓ {{ 'admin.testimonials.approve' | translate }}</button>
                  } @else if (t.status === 'APPROVED') {
                    <button type="button" class="danger" [disabled]="busy()" (click)="startReject(t)">{{ 'admin.testimonials.unpublish' | translate }}</button>
                    <button type="button" class="danger" [disabled]="busy()" (click)="remove(t)">{{ 'common.delete' | translate }}</button>
                  } @else {
                    <button type="button" class="danger" [disabled]="busy()" (click)="remove(t)">{{ 'common.delete' | translate }}</button>
                    <button type="button" class="approve" [disabled]="busy()" (click)="approve(t)">✓ {{ 'admin.testimonials.approve' | translate }}</button>
                  }
                </div>
              }
            </article>
          }
        </div>
        <app-pager [page]="page()" [totalPages]="totalPages()" (pageChange)="load($event)" />
      }
    </section>
  `,
  styleUrl: './admin-shared.scss',
  styles: `
    .toolbar { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 0.75rem; }
    .toolbar select { padding: 0.45rem 0.7rem; border: 1px solid var(--border); border-radius: 8px; background: var(--surface); font: inherit; }
    .count { margin-inline-start: 0.3rem; padding: 0 0.4rem; border-radius: 999px; background: var(--warning, #f59e0b); color: var(--text, #1f2937); font-size: 0.75rem; font-weight: 700; }
    .flash.ok-flash { border-color: #a7f3d0; background: var(--success-soft, #d1fae5); color: var(--success-strong, #047857); }
    .cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(340px, 100%), 1fr)); gap: 1rem; }
    .item { display: flex; flex-direction: column; gap: 0.65rem; min-width: 0; padding: 1.1rem; border: 1px solid var(--border); border-radius: 12px; background: var(--surface); box-shadow: var(--shadow-card, 0 1px 2px rgba(31, 41, 55, 0.05)); }
    .who { display: flex; align-items: center; gap: 0.7rem; min-width: 0; }
    .who div { display: flex; flex: 1; flex-direction: column; min-width: 0; }
    .who small, .date { color: var(--muted); font-size: 0.8rem; }
    .tag { padding: 0.1rem 0.5rem; border-radius: 999px; background: var(--warning-soft, #fef3c7); color: #92400e; font-size: 0.72rem; font-weight: 700; white-space: nowrap; }
    .date { margin: 0; }
    .body, .reason { margin: 0; padding: 0.6rem 0.75rem; border-radius: 8px; font-size: 0.9rem; line-height: 1.45; white-space: pre-line; overflow-wrap: anywhere; }
    .body { max-height: 10rem; overflow-y: auto; background: var(--bg); }
    .reason { background: #fef2f2; color: var(--danger, #b91c1c); font-size: 0.85rem; }
    video { width: 100%; max-height: 240px; border-radius: 8px; background: #000; }
    .link { align-self: flex-start; padding: 0; border: 0; background: none; color: var(--accent, #2563eb); font: inherit; font-weight: 600; cursor: pointer; }
    .feature { display: flex; flex-wrap: wrap; align-items: center; gap: 0.75rem; font-size: 0.85rem; }
    .check, .pos { display: flex; align-items: center; gap: 0.4rem; }
    .pos input { width: 5rem; padding: 0.3rem 0.5rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; }
    .reject-box { display: flex; flex-direction: column; gap: 0.35rem; font-size: 0.85rem; font-weight: 600; }
    .reject-box textarea { padding: 0.5rem 0.65rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; font-weight: 400; resize: vertical; }
    .decision { display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem; margin-top: auto; }
    .decision button { padding: 0.55rem 0.75rem; border: 1px solid var(--border); border-radius: 8px; background: transparent; color: inherit; font: inherit; font-size: 0.85rem; font-weight: 600; cursor: pointer; }
    .decision button:disabled { opacity: 0.45; cursor: not-allowed; }
    .decision .danger { border-color: #fecaca; color: var(--danger, #b91c1c); }
    .decision .approve { border-color: var(--success, #10b981); background: var(--success, #10b981); color: #fff; }
  `,
})
export class AdminTestimonialsComponent implements OnInit, OnDestroy {
  private readonly api = inject(TestimonialApiService);
  private readonly translate = inject(TranslateService);
  readonly count = inject(ModerationCountService);
  readonly lang = inject(LanguageService);

  readonly statuses: TestimonialStatus[] = ['PENDING', 'APPROVED', 'REJECTED'];
  readonly audiences: TestimonialAudience[] = ['LEARNER', 'INSTRUCTOR', 'SCHOOL'];
  readonly status = signal<TestimonialStatus>('PENDING');
  readonly audience = signal<TestimonialAudience | null>(null);
  readonly items = signal<AdminTestimonial[]>([]);
  readonly loading = signal(true);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly busy = signal(false);
  readonly rejecting = signal<number | null>(null);
  readonly reason = signal('');
  readonly message = signal<{ text: string; error: boolean } | null>(null);
  /** Vidéos déjà chargées (adresse locale temporaire par témoignage). */
  readonly videos = signal<Record<number, string>>({});

  ngOnInit(): void {
    this.load(0);
  }

  ngOnDestroy(): void {
    Object.values(this.videos()).forEach((url) => URL.revokeObjectURL(url));
  }

  showStatus(status: TestimonialStatus): void {
    this.status.set(status);
    this.load(0);
  }

  showAudience(value: string): void {
    this.audience.set((value || null) as TestimonialAudience | null);
    this.load(0);
  }

  load(page: number): void {
    this.loading.set(true);
    this.rejecting.set(null);
    this.api.adminList(this.status(), this.audience(), page, PAGE_SIZE).subscribe({
      next: (res) => {
        this.items.set(res.content);
        this.page.set(res.page);
        this.totalPages.set(res.totalPages);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
    this.count.refresh();
  }

  loadVideo(t: AdminTestimonial): void {
    this.api.videoBlob(t.id).subscribe({
      next: (blob) => this.videos.update((v) => ({ ...v, [t.id]: URL.createObjectURL(blob) })),
      error: () => this.flash(this.translate.instant('admin.testimonials.videoError'), true),
    });
  }

  approve(t: AdminTestimonial): void {
    this.run(this.api.approve(t.id), 'admin.testimonials.approved', t);
  }

  startReject(t: AdminTestimonial): void {
    this.rejecting.set(t.id);
    this.reason.set('');
  }

  reject(t: AdminTestimonial): void {
    const reason = this.reason().trim();
    if (reason) this.run(this.api.reject(t.id, reason), 'admin.testimonials.rejected', t);
  }

  update(t: AdminTestimonial, changes: { featured?: boolean; position?: number }): void {
    this.run(this.api.update(t.id, changes), 'admin.testimonials.updatedOk', t);
  }

  remove(t: AdminTestimonial): void {
    if (confirm(this.translate.instant('admin.testimonials.confirmDelete', { name: t.author.fullName }))) {
      this.run(this.api.adminDelete(t.id), 'admin.testimonials.deleted', t);
    }
  }

  private run(call: Observable<unknown>, key: string, t: AdminTestimonial): void {
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.flash(this.translate.instant(key, { name: t.author.fullName }), false);
        this.load(this.page());
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.flash(err.error?.message ?? this.translate.instant('admin.users.updateError'), true);
        this.load(this.page());
      },
    });
  }

  private flash(text: string, error: boolean): void {
    this.message.set({ text, error });
    setTimeout(() => this.message.set(null), 4000);
  }
}
