import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

/** Présentation de l'assistant pédagogique (accueil et page de l'assistant pour un visiteur). */
@Component({
  selector: 'app-assistant-intro',
  imports: [RouterLink, TranslatePipe],
  templateUrl: './assistant-intro.component.html',
  styleUrl: './assistant-intro.component.scss',
})
export class AssistantIntroComponent {
  /** Niveau du titre : `1` sur la page de l'assistant, `2` dans l'accueil. */
  readonly level = input<1 | 2>(2);
  readonly uses = ['choose', 'explain', 'practice', 'organise'] as const;
}
