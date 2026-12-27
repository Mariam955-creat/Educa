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
          @if (p.code === 'SCHOOL') {
            <span class="badge">{{ 'school.offer.popular' | translate }}</span>
          }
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
            @if (!p.trial && p.seats <= heldSeats()) {
              <span class="held">{{ (p.seats === heldSeats() ? 'school.offer.current' : 'school.offer.included') | translate }}</span>
            } @else {
              <button type="button" class="cta" [class.trial]="p.trial" [class.main]="p.code === 'SCHOOL'"
                [disabled]="busy() !== null" (click)="choose.emit(p)">
                {{ (busy() === p.code ? 'school.offer.redirecting' : p.trial ? 'school.offer.startTrial' : heldSeats() ? 'school.offer.upgrade' : key) | translate }}
              </button>
            }
          }
        </article>
      }
    </div>
  `,
  styles: `
    .plans { padding-top: 0.8rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(200px, 100%), 1fr)); gap: 1rem; }
    .plan { position: relative; transition: transform 0.15s, box-shadow 0.15s; display: flex; flex-direction: column; gap: 0.35rem; padding: 1.25rem; border: 1px solid var(--border, #dbe3ef);
      border-radius: 12px; background: var(--surface, #fff); text-align: center; }
    .plan:hover { transform: translateY(-3px); box-shadow: 0 10px 24px rgb(37 99 235 / 12%); }
    .plan.featured { border: 2px solid var(--accent, #2563eb); box-shadow: 0 8px 20px rgb(37 99 235 / 14%); }
    .badge { position: absolute; top: -0.75rem; left: 50%; transform: translateX(-50%); padding: 0.2rem 0.75rem; border-radius: 999px;
      background: var(--warning, #f59e0b); color: var(--text, #1f2937); font-size: 0.72rem; font-weight: 800; white-space: nowrap; }
    h3 { margin: 0; font-size: 1.05rem; }
    .seats { margin: 0; color: var(--muted, #6b7280); font-size: 0.9rem; }
    .price { margin: 0.4rem 0 0; font-size: 1.5rem; font-weight: 700; color: var(--accent, #2563eb); }
    .price small { font-size: 0.85rem; font-weight: 500; color: var(--muted, #6b7280); }
    .per { margin: 0 0 0.6rem; color: var(--muted, #6b7280); font-size: 0.8rem; }
    .cta { margin-top: auto; width: 100%; padding: 0.7rem 1rem; border: 2px solid var(--accent, #2563eb); border-radius: 10px;
      background: var(--surface, #fff); color: var(--accent, #2563eb); font: inherit; font-weight: 700; cursor: pointer;
      transition: background 0.15s, color 0.15s, box-shadow 0.15s; }
    .cta:hover:not(:disabled), .cta:focus-visible { background: var(--accent, #2563eb); color: #fff; box-shadow: 0 4px 12px rgb(37 99 235 / 25%); }
    .cta.main { background: var(--accent, #2563eb); color: #fff; }
    .cta.main:hover:not(:disabled) { background: var(--accent-strong, #1d4ed8); border-color: var(--accent-strong, #1d4ed8); }
    .cta.trial { border-color: var(--success, #10b981); color: var(--success-strong, #047857); }
    .cta.trial:hover:not(:disabled), .cta.trial:focus-visible { background: var(--success, #10b981); color: #fff; box-shadow: 0 4px 12px rgb(16 185 129 / 25%); }
    .cta:disabled { opacity: 0.55; cursor: wait; }
    .held { margin-top: auto; padding: 0.7rem 1rem; border-radius: 10px; background: var(--bg, #f1f5f9); color: var(--muted, #6b7280);
      font-weight: 700; font-size: 0.9rem; }
  `,
})
export class SchoolPlansComponent {
  readonly lang = inject(LanguageService);

  readonly plans = input.required<LicensePlan[]>();
  /** Libellé du bouton des formules payantes ; sans libellé, pas de bouton. */
  readonly actionKey = input<string | null>(null);
  /** Affiche la formule d'essai. */
  readonly showTrial = input(true);
  /** Places de la licence en cours : les formules identiques ou inférieures ne peuvent pas être achetées. */
  readonly heldSeats = input(0);
  /** Code de la formule en cours de traitement. */
  readonly busy = input<string | null>(null);
  readonly choose = output<LicensePlan>();

  readonly visible = computed(() => this.plans().filter((p) => p.active && (this.showTrial() || !p.trial)));
}
