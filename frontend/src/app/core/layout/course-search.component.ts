import { Component, ElementRef, HostListener, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { TranslatePipe } from '@ngx-translate/core';
import { Subject, catchError, debounceTime, filter, map, of, switchMap } from 'rxjs';

import { CourseApiService } from '../courses/course-api.service';
import { CourseSummary } from '../courses/course.models';
import { LanguageService } from '../i18n/language.service';
import { MoneyPipe } from '../i18n/money.pipe';
import { fallbackCover } from '../../shared/course-cover';

const MIN_LENGTH = 2;
const MAX_SUGGESTIONS = 6;
const DEBOUNCE_MS = 250;

interface Results {
  term: string;
  courses: CourseSummary[];
  total: number;
}

/**
 * Recherche de cours de l'en-tête, présente sur toutes les pages : suggestions pendant la saisie (souris ou
 * clavier), Entrée ouvre le catalogue filtré sur le texte saisi.
 */
@Component({
  selector: 'app-course-search',
  imports: [TranslatePipe, MoneyPipe],
  template: `
    <form role="search" (submit)="$event.preventDefault(); submit()">
      <input
        type="search"
        role="combobox"
        autocomplete="off"
        maxlength="100"
        aria-autocomplete="list"
        aria-controls="course-suggestions"
        [attr.aria-expanded]="open() && results() !== null"
        [attr.aria-activedescendant]="active() >= 0 ? 'course-suggestion-' + active() : null"
        [placeholder]="'catalog.searchPlaceholder' | translate"
        [attr.aria-label]="'catalog.searchPlaceholder' | translate"
        [value]="term()"
        (input)="onInput($any($event.target).value)"
        (focus)="open.set(true)"
        (keydown)="onKeydown($event)"
      />
      <button type="submit" [attr.aria-label]="'courseSearch.submit' | translate">🔍</button>
    </form>

    @if (open() && results(); as r) {
      <div class="panel">
        <div id="course-suggestions" role="listbox" [attr.aria-label]="'courseSearch.suggestions' | translate">
          @for (course of r.courses; track course.id; let i = $index) {
            <button
              type="button"
              role="option"
              tabindex="-1"
              class="item"
              [id]="'course-suggestion-' + i"
              [class.active]="active() === i"
              [attr.aria-selected]="active() === i"
              (mouseenter)="active.set(i)"
              (click)="openCourse(course)"
            >
              <span class="thumb" [style.background]="fallback(course.id)">
                @if (api.coverSrc(course.coverImageUrl); as src) {
                  <img [src]="src" alt="" />
                }
              </span>
              <span class="text">
                <span class="title">
                  @for (part of highlight(course.title, r.term); track $index) {
                    @if (part.match) {
                      <mark>{{ part.text }}</mark>
                    } @else {
                      <span>{{ part.text }}</span>
                    }
                  }
                </span>
                <span class="instructor">{{ course.instructorName }}</span>
              </span>
              <span class="price">
                @if (price(course); as amount) {
                  {{ amount | money: 'EUR' : lang.current() }}
                } @else {
                  {{ 'course.free' | translate }}
                }
              </span>
            </button>
          }
        </div>
        @if (r.total === 0) {
          <p class="empty">{{ 'courseSearch.empty' | translate: { term: r.term } }}</p>
        } @else {
          <button type="button" class="all" (click)="submit()">
            {{ 'courseSearch.all' | translate: { term: r.term, count: r.total } }}
          </button>
        }
      </div>
    }
  `,
  styles: `
    :host { position: relative; flex: 1 1 18rem; min-width: 0; max-width: 520px; }
    form { display: flex; margin: 0; border: 1px solid var(--border, #dbe3ef); border-radius: 999px; background: var(--bg, #eff6ff); overflow: hidden; }
    form:focus-within { border-color: var(--accent, #2563eb); box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.18); }
    input { flex: 1; min-width: 0; padding: 0.5rem 0.25rem 0.5rem 1rem; border: 0; outline: 0; box-shadow: none; background: transparent; color: var(--text, #1f2937); font: inherit; font-size: 0.9rem; }
    form button { padding: 0 0.9rem; border: 0; border-radius: 0; background: transparent; font-size: 0.95rem; cursor: pointer; }
    .panel { position: absolute; top: calc(100% + 0.5rem); left: 0; right: 0; z-index: 60; max-height: 70vh; overflow-y: auto; border: 1px solid var(--border, #dbe3ef); border-radius: 12px; background: var(--surface, #fff); box-shadow: 0 16px 40px rgba(17, 24, 39, 0.18); }
    .item { display: flex; align-items: center; gap: 0.75rem; width: 100%; padding: 0.6rem 0.9rem; border: 0; border-radius: 0; background: transparent; color: var(--text, #1f2937); font: inherit; text-align: start; cursor: pointer; }
    .item.active { background: var(--accent-soft, #eff6ff); }
    .thumb { flex: 0 0 56px; height: 36px; border-radius: 6px; overflow: hidden; }
    .thumb img { display: block; width: 100%; height: 100%; object-fit: cover; }
    .text { display: flex; flex: 1; flex-direction: column; min-width: 0; }
    .title { font-size: 0.88rem; font-weight: 600; overflow-wrap: anywhere; }
    mark { background: transparent; color: var(--accent, #2563eb); font-weight: 800; }
    .instructor { color: var(--muted, #6b7280); font-size: 0.76rem; }
    .price { flex: none; font-size: 0.82rem; font-weight: 700; }
    .empty { margin: 0; padding: 1rem; color: var(--muted, #6b7280); font-size: 0.88rem; overflow-wrap: anywhere; }
    .all { width: 100%; padding: 0.7rem 0.9rem; border: 0; border-top: 1px solid var(--border, #dbe3ef); border-radius: 0; background: transparent; color: var(--accent, #2563eb); font: inherit; font-size: 0.85rem; font-weight: 600; text-align: start; cursor: pointer; overflow-wrap: anywhere; }
    .all:hover { background: var(--accent-soft, #eff6ff); }
    @media (max-width: 760px) { :host { order: 10; flex-basis: 100%; max-width: none; } }
  `,
})
export class CourseSearchComponent {
  readonly api = inject(CourseApiService);
  readonly lang = inject(LanguageService);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly typed = new Subject<string>();

  readonly term = signal('');
  readonly open = signal(false);
  /** `null` : rien à montrer (texte trop court, ou API indisponible). */
  readonly results = signal<Results | null>(null);
  /** Suggestion sélectionnée au clavier, -1 = aucune. */
  readonly active = signal(-1);
  readonly fallback = fallbackCover;

  constructor() {
    this.typed
      .pipe(
        debounceTime(DEBOUNCE_MS),
        switchMap((term) =>
          term.length < MIN_LENGTH
            ? of(null)
            : this.api.catalog({ q: term, sort: 'POPULAR' }, 0, MAX_SUGGESTIONS).pipe(
                map((page): Results => ({ term, courses: page.content, total: page.totalElements })),
                catchError(() => of(null)),
              ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((results) => {
        // Le texte a pu être effacé ou changé entre-temps
        if (results && results.term !== this.term().trim()) return;
        this.active.set(-1);
        this.results.set(results);
      });

    // Sur le catalogue, le champ reprend la recherche de l'URL ; ailleurs il se vide
    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((e) => {
        const url = this.router.parseUrl(e.urlAfterRedirects);
        const onCatalog = url.root.children['primary']?.segments[0]?.path === 'catalog';
        this.term.set(onCatalog ? (url.queryParams['q'] ?? '') : '');
        this.close();
        this.results.set(null);
      });
  }

  onInput(value: string): void {
    this.term.set(value);
    this.open.set(true);
    this.active.set(-1);
    if (value.trim().length < MIN_LENGTH) this.results.set(null);
    this.typed.next(value.trim());
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      this.close();
      return;
    }
    const count = this.results()?.courses.length ?? 0;
    if (!count || (event.key !== 'ArrowDown' && event.key !== 'ArrowUp')) return;
    event.preventDefault();
    this.open.set(true);
    const step = event.key === 'ArrowDown' ? 1 : -1;
    // -1 (aucune) fait partie du cycle : on revient au texte saisi
    this.active.update((i) => ((i + 1 + step + count + 1) % (count + 1)) - 1);
  }

  /** Suggestion sélectionnée au clavier, sinon catalogue filtré sur le texte. */
  submit(): void {
    const selected = this.open() ? this.results()?.courses[this.active()] : undefined;
    if (selected) {
      this.openCourse(selected);
      return;
    }
    const q = this.term().trim();
    this.close();
    void this.router.navigate(['/catalog'], { queryParams: q ? { q } : {} });
  }

  openCourse(course: CourseSummary): void {
    this.close();
    void this.router.navigate(['/courses', course.slug]);
  }

  /** Prix réellement payé (promotion comprise) ; 0 = gratuit. */
  price(course: CourseSummary): number {
    return course.promoActive && course.promoPrice != null ? course.promoPrice : course.price;
  }

  /** Découpe le titre pour mettre en évidence la première occurrence du texte cherché. */
  highlight(title: string, term: string): { text: string; match: boolean }[] {
    const at = title.toLowerCase().indexOf(term.toLowerCase());
    if (at < 0) return [{ text: title, match: false }];
    return [
      { text: title.slice(0, at), match: false },
      { text: title.slice(at, at + term.length), match: true },
      { text: title.slice(at + term.length), match: false },
    ].filter((part) => part.text);
  }

  private close(): void {
    this.open.set(false);
    this.active.set(-1);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) this.close();
  }

  /** Sortie au clavier (Tab) : la liste ne reste pas ouverte par-dessus la page. */
  @HostListener('focusout', ['$event'])
  onFocusOut(event: FocusEvent): void {
    const next = event.relatedTarget as Node | null;
    if (next && !this.host.nativeElement.contains(next)) this.close();
  }
}
