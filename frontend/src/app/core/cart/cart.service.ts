import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';

import { AuthService } from '../auth/auth.service';
import { PaymentApiService } from '../payment/payment-api.service';

const KEY_PREFIX = 'educa.cart.';
const GUEST = 'guest';
/** Même limite que le serveur (CartCheckoutRequest). */
const CART_MAX = 20;

/**
 * Panier gardé dans le navigateur : seulement les identifiants des cours, jamais les prix (relus au serveur).
 * Un panier par compte, plus un panier « visiteur » qui rejoint celui du compte à la connexion.
 */
@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly auth = inject(AuthService);
  private readonly paymentApi = inject(PaymentApiService);

  private readonly userId = computed(() => this.auth.user()?.id ?? null);
  private readonly _ids = signal<number[]>([]);
  readonly ids = this._ids.asReadonly();
  readonly count = computed(() => this._ids().length);
  readonly full = computed(() => this.count() >= CART_MAX);
  /** Cours déjà achetés : jamais proposés à l'ajout. */
  private readonly owned = signal<ReadonlySet<number>>(new Set());

  /** Formateurs et administrateurs ouvrent les cours sans payer : pas de panier pour eux. */
  // Formateurs, admins et comptes élèves (licence école) n'achètent pas
  readonly enabled = computed(() => !this.auth.hasAnyRole(['INSTRUCTOR', 'ADMIN']) && !this.auth.isSchoolStudent());

  constructor() {
    effect(() => {
      const userId = this.userId();
      untracked(() => this.load(userId));
    });
  }

  has(id: number): boolean {
    return this._ids().includes(id);
  }

  canBuy(course: { id: number; price: number }): boolean {
    return this.enabled() && course.price > 0 && !this.owned().has(course.id);
  }

  add(id: number): void {
    if (!this.has(id) && !this.full()) this.save([...this._ids(), id]);
  }

  remove(...ids: number[]): void {
    this.save(this._ids().filter((id) => !ids.includes(id)));
  }

  /** Relit les achats et retire du panier les cours déjà payés. */
  refreshOwned(): void {
    const userId = this.userId();
    this.paymentApi.myInvoices().subscribe({
      next: (invoices) => {
        if (userId !== this.userId()) return; // compte changé entre-temps
        const owned = new Set(invoices.flatMap((i) => (i.courseId != null ? [i.courseId] : [])));
        this.owned.set(owned);
        if (this._ids().some((id) => owned.has(id))) this.remove(...owned);
      },
      error: () => undefined,
    });
  }

  private load(userId: number | null): void {
    this.owned.set(new Set());
    if (userId === null) {
      this._ids.set(read(GUEST));
      return;
    }
    const merged = [...new Set([...read(String(userId)), ...read(GUEST)])].slice(0, CART_MAX);
    localStorage.removeItem(KEY_PREFIX + GUEST);
    this.save(merged);
    if (this.enabled()) this.refreshOwned();
  }

  private save(ids: number[]): void {
    this._ids.set(ids);
    localStorage.setItem(KEY_PREFIX + (this.userId() ?? GUEST), JSON.stringify(ids));
  }
}

function read(owner: string): number[] {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(KEY_PREFIX + owner) ?? '[]');
    return Array.isArray(value) ? value.filter((id): id is number => Number.isInteger(id)) : [];
  } catch {
    return [];
  }
}
