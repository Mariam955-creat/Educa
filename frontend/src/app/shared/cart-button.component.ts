import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { CartService } from '../core/cart/cart.service';
import { CartIconComponent } from './cart-icon.component';

/** « Ajouter au panier », puis « Voir le panier » ; rien si le cours est gratuit ou déjà acheté. */
@Component({
  selector: 'app-cart-button',
  imports: [RouterLink, TranslatePipe, CartIconComponent],
  template: `
    @if (cart.canBuy(course())) {
      @if (cart.has(course().id)) {
        <a class="cart-btn in-cart" routerLink="/cart">✓ {{ 'cart.view' | translate }}</a>
      } @else {
        <button
          type="button"
          class="cart-btn"
          [disabled]="cart.full()"
          [attr.aria-label]="('cart.add' | translate) + ' : ' + course().title"
          (click)="cart.add(course().id)"
        >
          <app-cart-icon />{{ (cart.full() ? 'cart.full' : 'cart.add') | translate }}
        </button>
      }
    }
  `,
  styles: `
    :host { display: block; }
    .cart-btn { display: flex; align-items: center; justify-content: center; gap: 0.45rem; box-sizing: border-box; width: 100%; min-height: 2.5rem; padding: 0.4rem 0.8rem; border: 1px solid var(--accent, #2563eb); border-radius: 8px; background: var(--surface, #fff); color: var(--accent, #2563eb); font: inherit; font-size: 0.88rem; font-weight: 700; text-decoration: none; cursor: pointer; }
    .in-cart { border-color: transparent; background: var(--accent-soft, #eff6ff); }
    .cart-btn:hover:not(:disabled) { background: var(--accent, #2563eb); color: #fff; }
  `,
})
export class CartButtonComponent {
  readonly course = input.required<{ id: number; title: string; price: number }>();
  readonly cart = inject(CartService);
}
