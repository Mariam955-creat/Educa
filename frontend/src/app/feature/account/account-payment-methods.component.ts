import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

/**
 * Section « Modes de paiement » : moyens acceptés. Aucune carte n'est enregistrée par Omnia — chaque achat est
 * ponctuel et se paie sur la page du prestataire.
 */
@Component({
  selector: 'app-account-payment-methods',
  imports: [RouterLink, TranslatePipe],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.paymentMethods' | translate }}</h1>
      <div class="card">
        <strong>{{ 'settings.payment.none' | translate }}</strong>
        <span class="muted">{{ 'settings.payment.noneText' | translate }}</span>
      </div>
      <h2>{{ 'settings.payment.accepted' | translate }}</h2>
      <div class="card">
        <div>
          <strong>💳 {{ 'settings.payment.card' | translate }}</strong><br />
          <small class="muted">{{ 'settings.payment.cardText' | translate }}</small>
        </div>
        <div>
          <strong>📱 Orange Money</strong><br />
          <small class="muted">{{ 'settings.payment.orangeText' | translate }}</small>
        </div>
      </div>
      <p><a routerLink="../invoices">{{ 'settings.subscription.invoices' | translate }} →</a></p>
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountPaymentMethodsComponent {}
