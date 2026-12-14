import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Observable } from 'rxjs';

import { AuthService } from '../../core/auth/auth.service';
import { AvatarComponent } from '../../shared/avatar/avatar.component';

const MAX_BYTES = 5 * 1024 * 1024;

/** Section « Photo » : aperçu, envoi et retrait de la photo de profil. */
@Component({
  selector: 'app-account-photo',
  imports: [TranslatePipe, AvatarComponent],
  template: `
    <section class="page">
      <h1>{{ 'account.nav.photo' | translate }}</h1>
      @if (message()) {
        <p class="flash" role="status" [class.error]="isError()">{{ message() }}</p>
      }
      @if (auth.user(); as user) {
        <div class="card photo">
          <app-avatar [name]="user.fullName" [photoUrl]="user.photoUrl" [size]="140" />
          <p class="muted">{{ 'settings.photo.text' | translate }}</p>
          <input #picker type="file" hidden accept="image/png,image/jpeg,image/webp,image/gif" (change)="choose(picker)" />
          <div class="buttons">
            <button type="button" [disabled]="busy()" (click)="picker.click()">
              {{ (user.photoUrl ? 'settings.photo.replace' : 'settings.photo.add') | translate }}
            </button>
            @if (user.photoUrl) {
              <button type="button" class="ghost" [disabled]="busy()" (click)="remove()">
                {{ 'settings.photo.remove' | translate }}
              </button>
            }
          </div>
          <small class="muted">{{ 'settings.photo.formats' | translate }}</small>
        </div>
      }
    </section>
  `,
  styleUrl: './account-profile.component.scss',
})
export class AccountPhotoComponent {
  private readonly translate = inject(TranslateService);
  readonly auth = inject(AuthService);

  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly isError = signal(false);

  choose(picker: HTMLInputElement): void {
    const file = picker.files?.[0];
    picker.value = ''; // permet de rechoisir le même fichier
    if (!file) return;
    if (file.size > MAX_BYTES) {
      this.show(this.translate.instant('settings.photo.tooLarge'), true);
      return;
    }
    this.run(this.auth.uploadPhoto(file), 'settings.photo.saved');
  }

  remove(): void {
    this.run(this.auth.removePhoto(), 'settings.photo.removed');
  }

  private run(request: Observable<unknown>, successKey: string): void {
    this.busy.set(true);
    request.subscribe({
      next: () => {
        this.busy.set(false);
        this.show(this.translate.instant(successKey), false);
      },
      error: (err: HttpErrorResponse) => {
        this.busy.set(false);
        this.show(err.error?.message ?? this.translate.instant('settings.error'), true);
      },
    });
  }

  private show(text: string, isError: boolean): void {
    this.message.set(text);
    this.isError.set(isError);
  }
}
