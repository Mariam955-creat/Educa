import { UpperCasePipe } from '@angular/common';
import { Component, effect, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from './core/auth/auth.service';
import { AssistantButtonComponent } from './core/layout/assistant-button.component';
import { FooterComponent } from './core/layout/footer.component';
import { CourseSearchComponent } from './core/layout/course-search.component';
import { CartLinkComponent } from './core/layout/cart-link.component';
import { NotificationBellComponent } from './core/layout/notification-bell.component';
import { UserMenuComponent } from './core/layout/user-menu.component';
import { AppLang, LanguageService } from './core/i18n/language.service';
import { GlobeIconComponent } from './shared/globe-icon.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, TranslatePipe, UpperCasePipe, AssistantButtonComponent, CartLinkComponent, CourseSearchComponent, FooterComponent, GlobeIconComponent, NotificationBellComponent, UserMenuComponent],
  templateUrl: './app.component.html',
  styleUrl: './app.component.scss',
})
export class AppComponent {
  readonly auth = inject(AuthService);
  readonly lang = inject(LanguageService);

  constructor() {
    this.lang.init();
    // Mot de passe provisoire (compte élève créé par une école) : à changer avant toute autre page
    const router = inject(Router);
    const enforce = () => {
      if (this.auth.user()?.mustChangePassword && !router.url.startsWith('/account/security')) {
        void router.navigateByUrl('/account/security');
      }
    };
    router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(enforce);
    effect(enforce);
  }

  changeLang(value: string): void {
    this.lang.set(value as AppLang);
  }
}
