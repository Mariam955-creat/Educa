import { Component } from '@angular/core';

/** Globe filaire signalant le choix de la langue ; prend la couleur du texte voisin. */
@Component({
  selector: 'app-globe-icon',
  template: `
    <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" aria-hidden="true">
      <circle cx="12" cy="12" r="9" />
      <path d="M3 12h18M12 3c2.6 2.6 3.9 5.6 3.9 9s-1.3 6.4-3.9 9c-2.6-2.6-3.9-5.6-3.9-9S9.4 5.6 12 3Z" />
    </svg>
  `,
  styles: ':host { display: inline-flex; flex: none; }',
})
export class GlobeIconComponent {}
