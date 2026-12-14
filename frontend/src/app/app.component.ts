import { UpperCasePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { AuthService } from './core/auth/auth.service';
import { AssistantButtonComponent } from './core/layout/assistant-button.component';
import { CartLinkComponent } from './core/layout/cart-link.component';
import { CourseSearchComponent } from './core/layout/course-search.component';
import { NotificationBellComponent } from './core/layout/notification-bell.component';
import { UserMenuComponent } from './core/layout/user-menu.component';
import { AppLang, LanguageService } from './core/i18n/language.service';
import { GlobeIconComponent } from './shared/globe-icon.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, TranslatePipe, UpperCasePipe, AssistantButtonComponent, CartLinkComponent, CourseSearchComponent, GlobeIconComponent, NotificationBellComponent, UserMenuComponent],
  templateUrl: './app.component.html',
  styleUrl: './app.component.scss',
})
export class AppComponent {
  readonly auth = inject(AuthService);
  readonly lang = inject(LanguageService);
  readonly year = new Date().getFullYear();

  constructor() {
    this.lang.init();
  }

  changeLang(value: string): void {
    this.lang.set(value as AppLang);
  }
}
