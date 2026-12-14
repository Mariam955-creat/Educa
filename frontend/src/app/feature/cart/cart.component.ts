import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { catchError, concatMap, from, map, of, retry, throwError, timer, toArray } from 'rxjs';

import { AuthService } from '../../core/auth/auth.service';
import { CartService } from '../../core/cart/cart.service';
import { CourseApiService } from '../../core/courses/course-api.service';
import { CourseSummary } from '../../core/courses/course.models';
import { EnrollmentApiService } from '../../core/enrollments/enrollment-api.service';
import { LanguageService } from '../../core/i18n/language.service';
import { MoneyPipe } from '../../core/i18n/money.pipe';
import { PaymentApiService, PaymentProvider } from '../../core/payment/payment-api.service';
import { fallbackCover } from '../../shared/course-cover';

/** La confirmation de Stripe (webhook) peut arriver quelques secondes après le retour de l'apprenant. */
const ENROLL_RETRIES = 5;
const ENROLL_RETRY_DELAY_MS = 2000;
/** Cours en cours de paiement, gardés pendant le passage chez le prestataire. */
const PENDING_KEY = 'educa.cart.pending';

/** Panier : cours choisis, total au prix du jour, paiement en une fois. Public jusqu'au paiement. */
@Component({
  selector: 'app-cart',
  imports: [RouterLink, TranslatePipe, MoneyPipe],
  templateUrl: './cart.component.html',
  styleUrl: './cart.component.scss',
})
export class CartComponent {
  private readonly enrollmentApi = inject(EnrollmentApiService);
  private readonly paymentApi = inject(PaymentApiService);
  private readonly translate = inject(TranslateService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly api = inject(CourseApiService);
  readonly auth = inject(AuthService);
  readonly cart = inject(CartService);
  readonly lang = inject(LanguageService);

  private readonly loaded = signal<CourseSummary[] | null>(null);
  /** Un cours retiré disparaît tout de suite, sans attendre la relecture des prix. */
  readonly courses = computed(() => this.loaded()?.filter((c) => this.cart.has(c.id)) ?? null);
  readonly total = computed(() => sum(this.courses(), (c) => this.priceOf(c)));
  readonly fullTotal = computed(() => sum(this.courses(), (c) => c.price));

  readonly loadError = signal(false);
  /** Des cours du panier ne sont plus en vente et en ont été retirés. */
  readonly removedNotice = signal(false);
  readonly buying = signal<PaymentProvider | null>(null);
  readonly error = signal<string | null>(null);
  readonly notice = signal<'confirming' | 'success' | 'pending' | 'cancelled' | null>(null);

  constructor() {
    effect(() => {
      const ids = this.cart.ids();
      this.lang.current(); // titres traduits : relus au changement de langue
      untracked(() => this.load(ids));
    });
    this.handlePaymentReturn(this.route.snapshot.queryParamMap.get('payment'));
  }

  priceOf(course: CourseSummary): number {
    return course.promoActive && course.promoPrice != null ? course.promoPrice : course.price;
  }

  cover(course: CourseSummary): string {
    const src = this.api.coverSrc(course.coverImageUrl);
    return src ? `center / cover url("${src}")` : fallbackCover(course.id);
  }

  checkout(provider: PaymentProvider): void {
    const ids = this.courses()?.map((c) => c.id) ?? [];
    if (ids.length === 0) return;
    this.buying.set(provider);
    this.error.set(null);
    this.paymentApi.checkoutCart(ids, provider).subscribe({
      next: (res) => {
        sessionStorage.setItem(PENDING_KEY, JSON.stringify(ids));
        window.location.href = res.checkoutUrl;
      },
      error: (err: HttpErrorResponse) => {
        this.buying.set(null);
        this.error.set(err.error?.message ?? this.translate.instant('cart.checkoutError'));
        if (err.status === 409) this.cart.refreshOwned();
      },
    });
  }

  private load(ids: number[]): void {
    if (ids.length === 0) {
      this.loaded.set([]);
      return;
    }
    this.api.byIds(ids).subscribe({
      next: (found) => {
        const available = ids.flatMap((id) => found.filter((c) => c.id === id && c.price > 0));
        this.loadError.set(false);
        this.loaded.set(available);
        const missing = ids.filter((id) => !available.some((c) => c.id === id) && this.cart.has(id));
        if (missing.length > 0) {
          this.removedNotice.set(true);
          this.cart.remove(...missing);
        }
      },
      error: () => this.loadError.set(true),
    });
  }

  private handlePaymentReturn(payment: string | null): void {
    if (payment === 'cancelled') {
      this.notice.set('cancelled');
      this.endPaymentReturn();
    } else if (payment === 'success') {
      const ids = JSON.parse(sessionStorage.getItem(PENDING_KEY) ?? '[]') as number[];
      if (ids.length > 0) this.enrollAll(ids);
      else this.endPaymentReturn();
    }
  }

  /** Après le paiement : inscription à chaque cours. Tant qu'il en manque, recharger la page réessaie. */
  private enrollAll(ids: number[]): void {
    this.notice.set('confirming');
    from(ids)
      .pipe(
        concatMap((id) =>
          this.enrollmentApi.enroll(id).pipe(
            retry({
              count: ENROLL_RETRIES,
              delay: (err: HttpErrorResponse) => (err.status === 402 ? timer(ENROLL_RETRY_DELAY_MS) : throwError(() => err)),
            }),
            map(() => true),
            // 409 : déjà inscrit
            catchError((err: HttpErrorResponse) => of(err.status === 409)),
            map((enrolled) => ({ id, enrolled })),
          ),
        ),
        toArray(),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((results) => {
        this.cart.remove(...results.filter((r) => r.enrolled).map((r) => r.id));
        this.cart.refreshOwned();
        if (results.every((r) => r.enrolled)) {
          this.notice.set('success');
          this.endPaymentReturn();
        } else {
          this.notice.set('pending');
        }
      });
  }

  /** Adresse nettoyée : recharger la page ne rejoue pas un retour de paiement déjà traité. */
  private endPaymentReturn(): void {
    sessionStorage.removeItem(PENDING_KEY);
    void this.router.navigate([], { relativeTo: this.route, queryParams: {}, replaceUrl: true });
  }
}

/** Somme en centimes, pour ne pas afficher d'erreur d'arrondi. */
function sum(courses: CourseSummary[] | null, price: (c: CourseSummary) => number): number {
  return (courses ?? []).reduce((total, c) => total + Math.round(price(c) * 100), 0) / 100;
}
