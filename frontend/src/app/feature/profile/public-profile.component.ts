import { combineLatest } from 'rxjs';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';

import { MemberProfile } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { CourseApiService } from '../../core/courses/course-api.service';
import { CourseSummary } from '../../core/courses/course.models';
import { LanguageService } from '../../core/i18n/language.service';
import { LocalDatePipe } from '../../core/i18n/local-date.pipe';
import { AvatarComponent } from '../../shared/avatar/avatar.component';
import { CourseCardComponent } from '../../shared/course-card/course-card.component';

/** Profil public d'un membre : photo, titre, biographie et, pour un formateur, ses cours publiés. */
@Component({
  selector: 'app-public-profile',
  imports: [RouterLink, TranslatePipe, LocalDatePipe, AvatarComponent, CourseCardComponent],
  template: `
    <section class="page">
      @if (profile(); as p) {
        @if (isMe() && !p.visible) {
          <p class="notice">
            {{ 'publicProfile.hidden' | translate }}
            <a routerLink="/account/privacy">{{ 'publicProfile.change' | translate }}</a>
          </p>
        }
        <div class="head">
          <app-avatar [name]="p.fullName" [photoUrl]="p.photoUrl" [size]="112" />
          <div>
            <h1>{{ p.fullName }}</h1>
            @if (p.headline) {
              <p class="headline">{{ p.headline }}</p>
            }
            <p class="muted">
              {{ (p.instructor ? 'publicProfile.instructorSince' : 'publicProfile.memberSince')
                | translate: { date: (p.memberSince | localDate: 'long' : lang.current()) } }}
            </p>
            @if (isMe()) {
              <a routerLink="/account/profile">{{ 'publicProfile.edit' | translate }}</a>
            }
          </div>
        </div>
        @if (p.bio) {
          <h2>{{ 'publicProfile.about' | translate }}</h2>
          <p class="bio">{{ p.bio }}</p>
        } @else if (isMe()) {
          <p class="muted">{{ 'publicProfile.noBio' | translate }}</p>
        }
        @if (courses().length) {
          <h2>{{ 'publicProfile.courses' | translate }} ({{ courses().length }})</h2>
          <div class="courses">
            @for (course of courses(); track course.id) {
              <app-course-card [course]="course" />
            }
          </div>
        }
      } @else if (notFound()) {
        <h1>{{ 'publicProfile.notFound' | translate }}</h1>
        <p class="muted">{{ 'publicProfile.notFoundText' | translate }}</p>
      } @else {
        <p class="muted">{{ 'common.loading' | translate }}</p>
      }
    </section>
  `,
  styles: `
    .page { max-width: 1080px; margin: 0 auto; padding: 2rem 1.25rem; }
    .head { display: flex; flex-wrap: wrap; align-items: center; gap: 1.5rem; padding: 1.5rem; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #fff); }
    .head > div { flex: 1; min-width: min(240px, 100%); }
    .head h1, .head p { margin: 0 0 0.3rem; }
    .headline { font-weight: 600; }
    .muted { color: var(--muted, #6b7280); }
    h2 { margin: 2rem 0 0.75rem; font-size: 1.15rem; }
    .bio { max-width: 70ch; margin: 0; line-height: 1.6; white-space: pre-line; }
    .notice { margin: 0 0 1rem; padding: 0.75rem 1rem; border-radius: 8px; background: #fef3c7; color: #78350f; }
    .courses { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(240px, 100%), 1fr)); gap: 1.25rem; }
  `,
})
export class PublicProfileComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly courseApi = inject(CourseApiService);
  private readonly params = inject(ActivatedRoute).paramMap.pipe(takeUntilDestroyed());
  readonly lang = inject(LanguageService);
  private readonly langChanges = toObservable(this.lang.current).pipe(takeUntilDestroyed());

  readonly profile = signal<MemberProfile | null>(null);
  readonly courses = signal<CourseSummary[]>([]);
  readonly notFound = signal(false);
  readonly isMe = computed(() => this.profile()?.id === this.auth.user()?.id);

  ngOnInit(): void {
    // Rechargé aussi au changement de langue (titre et biographie traduits)
    combineLatest([this.params, this.langChanges]).subscribe(([params]) => this.load(Number(params.get('id'))));
  }

  private load(id: number): void {
    this.profile.set(null);
    this.courses.set([]);
    this.notFound.set(false);
    this.auth.memberProfile(id, this.lang.current()).subscribe({
      next: (profile) => {
        this.profile.set(profile);
        if (profile.instructor) {
          this.courseApi.catalog({ instructorId: id }, 0, 100).subscribe((page) => this.courses.set(page.content));
        }
      },
      error: () => this.notFound.set(true),
    });
  }
}
