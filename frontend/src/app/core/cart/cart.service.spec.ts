import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { AuthService } from '../auth/auth.service';
import { PaymentApiService } from '../payment/payment-api.service';
import { CartService } from './cart.service';

describe('CartService', () => {
  const user = signal<{ id: number } | null>(null);
  let invoices: { courseId?: number }[];
  let cart: CartService;

  beforeEach(() => {
    localStorage.clear();
    user.set(null);
    invoices = [];
    TestBed.configureTestingModule({
      providers: [
        { provide: AuthService, useValue: { user, hasAnyRole: () => false, isSchoolStudent: () => false } },
        { provide: PaymentApiService, useValue: { myInvoices: () => of(invoices) } },
      ],
    });
    cart = TestBed.inject(CartService);
    TestBed.flushEffects();
  });

  afterEach(() => localStorage.clear());

  function login(id: number | null) {
    user.set(id === null ? null : { id });
    TestBed.flushEffects();
  }

  it('ajoute un cours une seule fois et le retire', () => {
    cart.add(1);
    cart.add(1);
    cart.add(2);
    expect(cart.ids()).toEqual([1, 2]);
    cart.remove(1);
    expect(cart.ids()).toEqual([2]);
  });

  it('rattache le panier du visiteur au compte, sans le montrer au compte suivant', () => {
    cart.add(1);
    login(7);
    expect(cart.ids()).toEqual([1]);
    login(null);
    expect(cart.ids()).toEqual([]);
    login(8);
    expect(cart.ids()).toEqual([]);
    login(7);
    expect(cart.ids()).toEqual([1]);
  });

  it('retire les cours déjà achetés et ne les propose plus', () => {
    invoices = [{ courseId: 1 }, {}];
    cart.add(1);
    cart.add(2);
    login(7);
    expect(cart.ids()).toEqual([2]);
    expect(cart.canBuy({ id: 1, price: 10 })).toBeFalse();
    expect(cart.canBuy({ id: 3, price: 10 })).toBeTrue();
    expect(cart.canBuy({ id: 3, price: 0 })).toBeFalse();
  });
});
