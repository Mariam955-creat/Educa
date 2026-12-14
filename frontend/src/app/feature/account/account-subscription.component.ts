import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { PaymentApiService, Subscription } from '../../core/payment/payment-api.service';

/** Section « Abonnements » : état du pass de 30 jours et accès à l'offre. */
@Component({
  selector: 'app-account-subscription',
  imports: [RouterLink, TranslatePipe, MoneyPipe, LocalDatePipe],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.subscription' | translate }}</h1>
      @if (offer(); as o) {
        <div class="card">
          @if (o.active && o.accessUntil) {
            <strong>✓ {{ 'account.overview.subscriptionActive' | translate }}</strong>
            <span>{{ 'account.overview.subscriptionUntil' | translate: { date: (o.accessUntil | localDate: 'long' : lang.current()) } }}</span>
            <small class="muted">{{ 'subscription.renewHint' | translate: { days: o.days } }}</small>
          } @else {
            <strong>{{ 'account.overview.subscriptionNone' | translate }}</strong>
            <span>{{ 'account.overview.subscriptionOffer' | translate: { price: (o.price | money: o.currency : lang.current()) } }}</span>
          }
          <a class="button-link" routerLink="/subscription">
            {{ (o.active ? 'settings.subscription.renew' : 'settings.subscription.see') | translate }}
          </a>
        </div>
        <p><a routerLink="../invoices">{{ 'settings.subscription.invoices' | translate }} →</a></p>
      } @else if (failed()) {
        <p class="flash error">{{ 'settings.error' | translate }}</p>
      } @else {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountSubscriptionComponent implements OnInit {
  private readonly api = inject(PaymentApiService);
  readonly lang = inject(LanguageService);
  readonly offer = signal<Subscription | null>(null);
  readonly failed = signal(false);

  ngOnInit(): void {
    this.api.subscription().subscribe({
      next: (offer) => this.offer.set(offer),
      error: () => this.failed.set(true),
    });
  }
}
