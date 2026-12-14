import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { CartIconComponent } from '../../shared/cart-icon.component';
import { CartService } from '../cart/cart.service';

/** Panier de l'en-tête, avec le nombre de cours en attente. */
@Component({
  selector: 'app-cart-link',
  imports: [RouterLink, TranslatePipe, CartIconComponent],
  template: `
    @if (cart.enabled()) {
      <a routerLink="/cart" [attr.aria-label]="'cart.linkLabel' | translate: { count: cart.count() }" [attr.title]="'cart.title' | translate">
        <app-cart-icon />
        @if (cart.count() > 0) {
          <span class="dot" aria-hidden="true">{{ cart.count() }}</span>
        }
      </a>
    }
  `,
  styles: `
    a { position: relative; display: inline-flex; padding: 0.4rem 0.5rem; border: 1px solid var(--border, #dbe3ef); border-radius: 8px; background: var(--surface, #fff); color: var(--text, #1f2937); }
    a:hover { border-color: var(--accent, #2563eb); color: var(--accent, #2563eb); }
    .dot { position: absolute; top: -0.45rem; right: -0.45rem; min-width: 1.15rem; padding: 0.05rem 0.3rem; border-radius: 999px; background: var(--accent, #2563eb); color: #fff; font-size: 0.68rem; font-weight: 700; text-align: center; }
  `,
})
export class CartLinkComponent {
  readonly cart = inject(CartService);
}
