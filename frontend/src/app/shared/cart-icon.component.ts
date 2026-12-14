import { Component } from '@angular/core';

/** Panier filaire, même trait que le globe de l'en-tête ; prend la couleur du texte voisin. */
@Component({
  selector: 'app-cart-icon',
  template: `
    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d="M3 4h2.2l2.3 11h10.2L20 7.5H6" />
      <circle cx="9" cy="19" r="1.4" />
      <circle cx="16.5" cy="19" r="1.4" />
    </svg>
  `,
  styles: ':host { display: inline-flex; flex: none; }',
})
export class CartIconComponent {}
