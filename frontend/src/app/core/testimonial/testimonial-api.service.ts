import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { Page } from '../admin/admin.models';
import { API_BASE_URL } from '../api';
import {
  AdminTestimonial,
  MyTestimonialState,
  Testimonial,
  TestimonialAudience,
  TestimonialRequest,
  TestimonialStatus,
  TestimonialSummary,
} from './testimonial.models';

/** Témoignages : affichage public, « Mon témoignage » et modération. */
@Injectable({ providedIn: 'root' })
export class TestimonialApiService {
  private readonly http = inject(HttpClient);
  private readonly base = API_BASE_URL;

  // --- public ---

  published(options: { audience?: TestimonialAudience; featured?: boolean; lang: string; page?: number; size?: number }): Observable<Page<Testimonial>> {
    let params = new HttpParams().set('lang', options.lang).set('page', options.page ?? 0).set('size', options.size ?? 12);
    if (options.audience) params = params.set('audience', options.audience);
    if (options.featured) params = params.set('featured', true);
    return this.http.get<Page<Testimonial>>(`${this.base}/testimonials`, { params });
  }

  summary(): Observable<TestimonialSummary> {
    return this.http.get<TestimonialSummary>(`${this.base}/testimonials/summary`);
  }

  /** Adresse directe de la vidéo d'un témoignage publié (balise `<video>`, sans en-tête d'authentification). */
  videoUrl(id: number): string {
    return `${this.base}/testimonials/${id}/video`;
  }

  /** Vidéo lue avec authentification (témoignage pas encore publié : auteur ou admin). */
  videoBlob(id: number): Observable<Blob> {
    return this.http.get(`${this.base}/testimonials/${id}/video`, { responseType: 'blob' });
  }

  // --- mon témoignage ---

  mine(): Observable<MyTestimonialState> {
    return this.http.get<MyTestimonialState>(`${this.base}/me/testimonial`);
  }

  save(request: TestimonialRequest): Observable<MyTestimonialState> {
    return this.http.put<MyTestimonialState>(`${this.base}/me/testimonial`, request);
  }

  remove(): Observable<void> {
    return this.http.delete<void>(`${this.base}/me/testimonial`);
  }

  uploadVideo(file: File): Observable<MyTestimonialState> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<MyTestimonialState>(`${this.base}/me/testimonial/video`, form);
  }

  removeVideo(): Observable<MyTestimonialState> {
    return this.http.delete<MyTestimonialState>(`${this.base}/me/testimonial/video`);
  }

  // --- modération ---

  adminList(status: TestimonialStatus | null, audience: TestimonialAudience | null, page = 0, size = 20): Observable<Page<AdminTestimonial>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) params = params.set('status', status);
    if (audience) params = params.set('audience', audience);
    return this.http.get<Page<AdminTestimonial>>(`${this.base}/admin/testimonials`, { params });
  }

  approve(id: number): Observable<AdminTestimonial> {
    return this.http.post<AdminTestimonial>(`${this.base}/admin/testimonials/${id}/approve`, {});
  }

  reject(id: number, reason: string): Observable<AdminTestimonial> {
    return this.http.post<AdminTestimonial>(`${this.base}/admin/testimonials/${id}/reject`, { reason });
  }

  update(id: number, changes: { featured?: boolean; position?: number }): Observable<AdminTestimonial> {
    return this.http.patch<AdminTestimonial>(`${this.base}/admin/testimonials/${id}`, changes);
  }

  adminDelete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/admin/testimonials/${id}`);
  }
}
