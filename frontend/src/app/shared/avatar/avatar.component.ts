import { Component, computed, input } from '@angular/core';

/** Avatar rond : photo de profil, sinon initiales du nom (« Amina Bah » → « AB »). Décoratif : le nom est écrit à côté. */
@Component({
  selector: 'app-avatar',
  template: `
    @if (photoUrl(); as src) {
      <img [src]="src" alt="" />
    } @else {
      {{ initials() }}
    }
  `,
  styles: `
    :host { display: grid; flex-shrink: 0; place-items: center; overflow: hidden; border-radius: 50%; background: var(--brand-gradient, linear-gradient(135deg, #2563eb, #1e40af)); color: #fff; font-weight: 700; letter-spacing: 0.02em; }
    img { width: 100%; height: 100%; object-fit: cover; }
  `,
  host: {
    'aria-hidden': 'true',
    '[style.width.px]': 'size()',
    '[style.height.px]': 'size()',
    '[style.font-size.px]': 'size() * 0.37',
  },
})
export class AvatarComponent {
  readonly name = input.required<string>();
  readonly photoUrl = input<string | null | undefined>(null);
  readonly size = input(34);

  readonly initials = computed(() => {
    const words = this.name().trim().split(/\s+/).filter(Boolean);
    return ((words[0]?.[0] ?? '?') + (words.length > 1 ? words[words.length - 1][0] : '')).toUpperCase();
  });
}
