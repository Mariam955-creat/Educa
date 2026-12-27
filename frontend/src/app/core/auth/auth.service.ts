import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';

import { API_BASE_URL } from '../api';
import { MemberProfile, ProfileUpdate, RegisterRequest, RoleName, TokenResponse, User } from './auth.models';

const ACCESS_KEY = 'educa.accessToken';
const REFRESH_KEY = 'educa.refreshToken';
const USER_KEY = 'educa.user';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly _user = signal<User | null>(readJson<User>(USER_KEY));
  readonly user = this._user.asReadonly();
  readonly isAuthenticated = computed(() => this._user() !== null && this.accessToken !== null);
  /** Compte élève créé par une école : cours de la licence uniquement, pas d'achat. */
  readonly isSchoolStudent = computed(() => !!this._user()?.username);

  get accessToken(): string | null {
    return localStorage.getItem(ACCESS_KEY);
  }

  get refreshToken(): string | null {
    return localStorage.getItem(REFRESH_KEY);
  }

  register(body: RegisterRequest): Observable<User> {
    return this.http.post<User>(`${API_BASE_URL}/auth/register`, body);
  }

  login(email: string, password: string): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>(`${API_BASE_URL}/auth/login`, { email, password })
      .pipe(tap((res) => this.store(res)));
  }

  refresh(): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>(`${API_BASE_URL}/auth/refresh`, { refreshToken: this.refreshToken })
      .pipe(tap((res) => this.store(res)));
  }

  updatePreferredLanguage(preferredLanguage: string): Observable<User> {
    return this.updateMe({ preferredLanguage });
  }

  updateProfile(body: ProfileUpdate): Observable<User> {
    return this.updateMe(body);
  }

  /** Change le mot de passe ; le serveur révoque les autres sessions et renvoie de nouveaux jetons pour celle-ci. */
  changePassword(currentPassword: string, newPassword: string): Observable<TokenResponse> {
    return this.http
      .post<TokenResponse>(`${API_BASE_URL}/auth/me/password`, { currentPassword, newPassword })
      .pipe(tap((res) => this.store(res)));
  }

  /** Déconnecte les autres appareils ; cette session reste ouverte. */
  revokeOtherSessions(): Observable<void> {
    return this.http.post<void>(`${API_BASE_URL}/auth/me/sessions/revoke-others`, { refreshToken: this.refreshToken });
  }

  /** Clôture le compte, puis ferme la session locale et revient à l'accueil. */
  closeAccount(password: string): Observable<void> {
    return this.http.post<void>(`${API_BASE_URL}/auth/me/close`, { password }).pipe(
      tap(() => {
        this.clear();
        void this.router.navigate(['/']);
      }),
    );
  }

  private updateMe(body: ProfileUpdate): Observable<User> {
    return this.http.patch<User>(`${API_BASE_URL}/auth/me`, body).pipe(tap((user) => this.storeUser(user)));
  }

  /** @param lang langue de l'interface : titre et biographie traduits */
  memberProfile(id: number, lang?: string): Observable<MemberProfile> {
    const params: Record<string, string> = lang ? { displayLanguage: lang } : {};
    return this.http.get<MemberProfile>(`${API_BASE_URL}/users/${id}/profile`, { params });
  }

  uploadPhoto(file: File): Observable<User> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<User>(`${API_BASE_URL}/auth/me/photo`, body).pipe(tap((user) => this.storeUser(user)));
  }

  removePhoto(): Observable<User> {
    return this.http.delete<User>(`${API_BASE_URL}/auth/me/photo`).pipe(tap((user) => this.storeUser(user)));
  }

  private storeUser(user: User): void {
    this._user.set(user);
    localStorage.setItem(USER_KEY, JSON.stringify(user));
  }

  logout(): void {
    const token = this.refreshToken;
    if (token) {
      this.http.post(`${API_BASE_URL}/auth/logout`, { refreshToken: token }).subscribe({ error: () => undefined });
    }
    this.clear();
    void this.router.navigate(['/login']);
  }

  hasRole(role: RoleName): boolean {
    return this._user()?.roles.includes(role) ?? false;
  }

  hasAnyRole(roles: RoleName[]): boolean {
    return roles.some((r) => this.hasRole(r));
  }

  /** Route d'accueil selon le rôle principal. */
  homePathForRole(): string {
    if (this.hasRole('ADMIN')) return '/admin';
    if (this.hasRole('INSTRUCTOR')) return '/instructor';
    if (this.hasRole('SCHOOL_ADMIN')) return '/my-school';
    if (this.isSchoolStudent()) return '/school-courses';
    return '/account';
  }

  private store(res: TokenResponse): void {
    localStorage.setItem(ACCESS_KEY, res.accessToken);
    localStorage.setItem(REFRESH_KEY, res.refreshToken);
    localStorage.setItem(USER_KEY, JSON.stringify(res.user));
    this._user.set(res.user);
  }

  private clear(): void {
    localStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(USER_KEY);
    this._user.set(null);
  }
}

function readJson<T>(key: string): T | null {
  const raw = localStorage.getItem(key);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return null;
  }
}
