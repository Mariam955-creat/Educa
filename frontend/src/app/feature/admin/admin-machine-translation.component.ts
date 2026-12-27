import { forkJoin } from 'rxjs';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { API_BASE_URL } from '../../core/api';

interface TranslationStatus {
  enabled: boolean;
  characterCount: number | null;
  characterLimit: number | null;
  stored: number;
  pending: number;
}

/**
 * Traduction automatique des contenus (DeepL) : état, quota du mois, et traduction d'avance de tout le catalogue
 * (utile pour les cours déjà en base ; sinon chaque page se traduit à sa première visite).
 */
@Component({
  selector: 'app-admin-machine-translation',
  imports: [TranslatePipe],
  template: `
    <section class="card mt">
      <h2>🌍 {{ 'admin.machineTranslation.title' | translate }}</h2>
      @if (status(); as s) {
        @if (!s.enabled) {
          <p class="warn">{{ 'admin.machineTranslation.disabled' | translate }}</p>
        } @else {
          <p class="muted">{{ 'admin.machineTranslation.hint' | translate }}</p>
          @if (s.characterLimit) {
            <div class="quota">
              <div class="bar"><span [style.width.%]="percent(s)"></span></div>
              <small>{{ 'admin.machineTranslation.quota' | translate: { used: s.characterCount!.toLocaleString(), limit: s.characterLimit.toLocaleString(), percent: percent(s) } }}</small>
            </div>
          }
          <p>{{ 'admin.machineTranslation.stored' | translate: { stored: s.stored, pending: s.pending } }}</p>
          <div class="row">
            <button type="button" class="primary" [disabled]="busy()" (click)="translateAll()">{{ 'admin.machineTranslation.translateAll' | translate }}</button>
            <button type="button" class="ghost" [disabled]="busy()" (click)="load()">{{ 'admin.machineTranslation.refresh' | translate }}</button>
          </div>
        }
      }
      @if (message(); as m) { <p class="ok" role="status">{{ m }}</p> }
    </section>
  `,
  styles: `
    .mt { margin-top: 1.5rem; display: grid; gap: 0.6rem; }
    h2 { margin: 0; font-size: 1.1rem; }
    p { margin: 0; }
    .quota { display: grid; gap: 0.25rem; max-width: 28rem; }
    .bar { height: 8px; border-radius: 999px; background: #e5e7eb; overflow: hidden; }
    .bar span { display: block; height: 100%; background: var(--accent, #2563eb); }
    .row { display: flex; gap: 0.5rem; flex-wrap: wrap; }
    .warn { color: var(--warning-text, #92400e); }
    .ok { color: var(--success-text, #047857); }
  `,
})
export class AdminMachineTranslationComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly translate = inject(TranslateService);

  readonly status = signal<TranslationStatus | null>(null);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.http.get<TranslationStatus>(`${API_BASE_URL}/admin/translations/status`).subscribe({
      next: (s) => this.status.set(s),
    });
  }

  percent(s: TranslationStatus): number {
    return s.characterLimit ? Math.min(100, Math.round(((s.characterCount ?? 0) / s.characterLimit) * 100)) : 0;
  }

  translateAll(): void {
    this.busy.set(true);
    this.message.set(null);
    forkJoin({
      courses: this.http.post<{ courses: number }>(`${API_BASE_URL}/admin/courses/translate`, {}),
      quizzes: this.http.post<{ quizzes: number }>(`${API_BASE_URL}/admin/quizzes/translate`, {}),
    }).subscribe({
      next: (r) => {
        this.busy.set(false);
        this.message.set(this.translate.instant('admin.machineTranslation.started',
          { count: r.courses.courses, quizzes: r.quizzes.quizzes }));
        setTimeout(() => this.load(), 3000);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.message.set(err.error?.message ?? null);
      },
    });
  }
}
