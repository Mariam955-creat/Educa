import { Component, computed, inject, input, output } from '@angular/core';
import { TranslatePipe } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { LicensePlan } from '../../core/school/school.models';

/** Cartes des formules école (places, prix par an et par élève), avec un bouton par formule. */
@Component({
  selector: 'app-school-plans',
  imports: [TranslatePipe, MoneyPipe],
  template: `
    <div class="plans">
      @for (p of visible(); track p.code) {
        <article class="plan" [class.featured]="p.code === 'SCHOOL'">
          <h3>{{ 'school.plans.' + p.code | translate }}</h3>
          <p class="seats">{{ 'school.offer.seats' | translate: { seats: p.seats } }}</p>
          @if (p.trial) {
            <p class="price">{{ 'school.offer.free' | translate }}</p>
            <p class="per">{{ 'school.offer.days' | translate: { days: p.durationDays } }}</p>
          } @else {
            <p class="price">{{ p.price | money: 'EUR' : lang.current() }}<small> / {{ 'school.offer.year' | translate }}</small></p>
            <p class="per">{{ 'school.offer.perStudent' | translate: { price: (p.price / p.seats | money: 'EUR' : lang.current()) } }}</p>
          }
          @if (actionKey(); as key) {
            <button type="button" [class.primary]="!p.trial" [disabled]="busy() !== null"
              (click)="choose.emit(p)">
              {{ (busy() === p.code ? 'school.offer.redirecting' : p.trial ? 'school.offer.startTrial' : key) | translate }}
            </button>
          }
        </article>
      }
    </div>
  `,
  styles: `
    .plans { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(200px, 100%), 1fr)); gap: 1rem; }
    .plan { display: flex; flex-direction: column; gap: 0.35rem; padding: 1.25rem; border: 1px solid var(--border, #dbe3ef);
      border-radius: 12px; background: var(--surface, #fff); text-align: center; }
    .plan.featured { border: 2px solid var(--accent, #2563eb); }
    h3 { margin: 0; font-size: 1.05rem; }
    .seats { margin: 0; color: var(--muted, #6b7280); font-size: 0.9rem; }
    .price { margin: 0.4rem 0 0; font-size: 1.5rem; font-weight: 700; color: var(--accent, #2563eb); }
    .price small { font-size: 0.85rem; font-weight: 500; color: var(--muted, #6b7280); }
    .per { margin: 0 0 0.6rem; color: var(--muted, #6b7280); font-size: 0.8rem; }
    button { margin-top: auto; }
  `,
})
export class SchoolPlansComponent {
  readonly lang = inject(LanguageService);

  readonly plans = input.required<LicensePlan[]>();
  /** Libellé du bouton des formules payantes ; sans libellé, pas de bouton. */
  readonly actionKey = input<string | null>(null);
  /** Affiche la formule d'essai. */
  readonly showTrial = input(true);
  /** Code de la formule en cours de traitement. */
  readonly busy = input<string | null>(null);
  readonly choose = output<LicensePlan>();

  readonly visible = computed(() => this.plans().filter((p) => p.active && (this.showTrial() || !p.trial)));
}
