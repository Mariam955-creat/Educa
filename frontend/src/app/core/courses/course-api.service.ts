import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { API_BASE_URL } from '../api';
import { LanguageService } from '../i18n/language.service';
import {
  CatalogFilters,
  ChapterFormValue,
  ChapterItem,
  ContentFormValue,
  ContentItem,
  LessonFile,
  CourseDetail,
  CourseFormValue,
  CourseRating,
  CourseSchoolAccess,
  CourseReview,
  MyReview,
  TrashedCourse,
  CourseSummary,
  CourseTranslationEdit,
  GradeLevel,
  Page,
  UpdateCourseTranslationRequest,
} from './course.models';

@Injectable({ providedIn: 'root' })
export class CourseApiService {
  private readonly http = inject(HttpClient);
  private readonly language = inject(LanguageService);
  private readonly base = API_BASE_URL;

  /** Langue d'affichage courante (interface) — utilisée pour demander la traduction du contenu, si elle existe. */
  private get displayLanguage(): string {
    return this.language.current();
  }

  /** Catalogue public ; seuls les filtres renseignés sont envoyés. */
  catalog(filters: CatalogFilters = {}, page = 0, size = 20): Observable<Page<CourseSummary>> {
    let params = new HttpParams()
      .set('page', page)
      .set('size', size)
      .set('displayLanguage', this.displayLanguage);
    if (filters.q) params = params.set('q', filters.q);
    if (filters.language) params = params.set('language', filters.language);
    if (filters.category) params = params.set('category', filters.category);
    if (filters.level) params = params.set('level', filters.level);
    if (filters.maxPrice != null) params = params.set('maxPrice', filters.maxPrice);
    if (filters.minRating != null) params = params.set('minRating', filters.minRating);
    if (filters.promo) params = params.set('promo', true);
    if (filters.instructorId != null) params = params.set('instructorId', filters.instructorId);
    if (filters.sort) params = params.set('sort', filters.sort);
    return this.http.get<Page<CourseSummary>>(`${this.base}/courses`, { params });
  }

  /** Cours en ligne parmi `ids` (contenu du panier) ; ceux qui ne sont plus publiés sont absents. */
  byIds(ids: number[]): Observable<CourseSummary[]> {
    const params = new HttpParams()
      .set('ids', ids.join(','))
      .set('size', 100)
      .set('displayLanguage', this.displayLanguage);
    return this.http.get<Page<CourseSummary>>(`${this.base}/courses`, { params }).pipe(map((page) => page.content));
  }

  /**
   * @param translated si `true`, demande la traduction dans la langue d'interface courante (page de
   * consultation publique) ; si `false` (défaut), renvoie toujours le contenu original — utilisé par
   * l'éditeur formateur, qui doit éditer le texte source et jamais l'écraser avec une traduction affichée.
   */
  detail(slug: string, translated = false): Observable<CourseDetail> {
    let params = new HttpParams();
    if (translated) params = params.set('displayLanguage', this.displayLanguage);
    return this.http.get<CourseDetail>(`${this.base}/courses/${slug}`, { params });
  }

  translationLanguages(courseId: number): Observable<string[]> {
    return this.http.get<string[]>(`${this.base}/courses/${courseId}/translations`);
  }

  translation(courseId: number, lang: string): Observable<CourseTranslationEdit> {
    return this.http.get<CourseTranslationEdit>(`${this.base}/courses/${courseId}/translations/${lang}`);
  }

  saveTranslation(
    courseId: number,
    lang: string,
    body: UpdateCourseTranslationRequest,
  ): Observable<CourseTranslationEdit> {
    return this.http.put<CourseTranslationEdit>(`${this.base}/courses/${courseId}/translations/${lang}`, body);
  }

  deleteTranslation(courseId: number, lang: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/courses/${courseId}/translations/${lang}`);
  }

  myCourses(): Observable<CourseSummary[]> {
    return this.http.get<CourseSummary[]>(`${this.base}/instructor/courses`);
  }

  createCourse(body: CourseFormValue): Observable<CourseSummary> {
    return this.http.post<CourseSummary>(`${this.base}/courses`, body);
  }

  updateCourse(id: number, body: CourseFormValue): Observable<CourseSummary> {
    return this.http.put<CourseSummary>(`${this.base}/courses/${id}`, body);
  }

  /** Met le cours à la corbeille (restaurable). */
  deleteCourse(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/courses/${id}`);
  }

  trash(): Observable<TrashedCourse[]> {
    return this.http.get<TrashedCourse[]>(`${this.base}/instructor/trash/courses`);
  }

  restoreCourse(id: number): Observable<CourseSummary> {
    return this.http.post<CourseSummary>(`${this.base}/courses/${id}/restore`, {});
  }

  deleteCoursePermanently(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/courses/${id}/permanent`);
  }

  /** Soumet le cours à la validation de l'administration (ou le resoumet après un refus). */
  submitForReview(id: number): Observable<CourseSummary> {
    return this.http.post<CourseSummary>(`${this.base}/courses/${id}/submit-review`, {});
  }

  setPublished(id: number, published: boolean): Observable<CourseSummary> {
    return this.http.post<CourseSummary>(
      `${this.base}/courses/${id}/${published ? 'publish' : 'unpublish'}`,
      {},
    );
  }

  addChapter(courseId: number, body: ChapterFormValue): Observable<ChapterItem> {
    return this.http.post<ChapterItem>(`${this.base}/courses/${courseId}/chapters`, body);
  }

  deleteChapter(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/chapters/${id}`);
  }

  addContent(chapterId: number, body: ContentFormValue): Observable<ContentItem> {
    return this.http.post<ContentItem>(`${this.base}/chapters/${chapterId}/contents`, body);
  }

  updateContent(id: number, body: ContentFormValue): Observable<ContentItem> {
    return this.http.put<ContentItem>(`${this.base}/contents/${id}`, body);
  }

  /** Ajoute ou remplace la vidéo, le document ou la photo d'une leçon. */
  uploadLessonFile(contentId: number, slot: LessonFile, file: File): Observable<ContentItem> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<ContentItem>(`${this.base}/contents/${contentId}/${slot}`, form);
  }

  removeLessonFile(contentId: number, slot: LessonFile): Observable<ContentItem> {
    return this.http.delete<ContentItem>(`${this.base}/contents/${contentId}/${slot}`);
  }

  lessonFile(contentId: number, slot: LessonFile): Observable<Blob> {
    return this.http.get(`${this.base}/contents/${contentId}/${slot}`, { responseType: 'blob' });
  }

  deleteContent(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/contents/${id}`);
  }

  uploadFile(contentId: number, file: File): Observable<ContentItem> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<ContentItem>(`${this.base}/contents/${contentId}/file`, form);
  }

  downloadFile(contentId: number): Observable<Blob> {
    return this.http.get(`${this.base}/contents/${contentId}/file`, { responseType: 'blob' });
  }

  /** URL affichable d'une couverture : le backend renvoie un chemin `/api/v1/...`, rebasé sur `API_BASE_URL`. */
  coverSrc(coverImageUrl: string | null | undefined): string | null {
    return coverImageUrl ? this.base + coverImageUrl.replace(/^\/api\/v1/, '') : null;
  }

  /** Couverture lue avec le jeton (aperçu de l'éditeur : un cours non publié n'a pas de couverture publique). */
  /** Vidéo de démo lue avec le jeton (aperçu de l'éditeur : un brouillon n'a pas de vidéo publique). */
  previewBlob(courseId: number): Observable<Blob> {
    return this.http.get(`${this.base}/courses/${courseId}/preview`, { responseType: 'blob' });
  }

  uploadPreview(courseId: number, file: File): Observable<CourseSummary> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<CourseSummary>(`${this.base}/courses/${courseId}/preview`, form);
  }

  removePreview(courseId: number): Observable<CourseSummary> {
    return this.http.delete<CourseSummary>(`${this.base}/courses/${courseId}/preview`);
  }

  coverBlob(courseId: number): Observable<Blob> {
    return this.http.get(`${this.base}/courses/${courseId}/cover`, { responseType: 'blob' });
  }

  uploadCover(courseId: number, file: File): Observable<CourseSummary> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<CourseSummary>(`${this.base}/courses/${courseId}/cover`, form);
  }

  removeCover(courseId: number): Observable<CourseSummary> {
    return this.http.delete<CourseSummary>(`${this.base}/courses/${courseId}/cover`);
  }

  rating(courseId: number): Observable<CourseRating> {
    return this.http.get<CourseRating>(`${this.base}/courses/${courseId}/rating`);
  }

  /** @param comment avis écrit facultatif (vide = note seule) */
  rate(courseId: number, stars: number, comment?: string): Observable<CourseRating> {
    return this.http.put<CourseRating>(`${this.base}/courses/${courseId}/rating`, { stars, comment });
  }

  myReviews(): Observable<MyReview[]> {
    return this.http.get<MyReview[]>(`${this.base}/me/reviews`);
  }

  deleteMyReview(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/me/reviews/${id}`);
  }

  reviews(courseId: number, page = 0, size = 5): Observable<Page<CourseReview>> {
    // Avis traduits dans la langue de l'interface (traduction automatique)
    const params = new HttpParams().set('page', page).set('size', size)
      .set('displayLanguage', this.language.current());
    return this.http.get<Page<CourseReview>>(`${this.base}/courses/${courseId}/reviews`, { params });
  }

  /** Niveaux scolaires actifs (liste publique). */
  gradeLevels(): Observable<GradeLevel[]> {
    return this.http.get<GradeLevel[]>(`${this.base}/grade-levels`);
  }

  schoolAccess(courseId: number): Observable<CourseSchoolAccess> {
    return this.http.get<CourseSchoolAccess>(`${this.base}/courses/${courseId}/school-access`);
  }

  updateSchoolAccess(courseId: number, schoolEligible: boolean, gradeLevelIds: number[]): Observable<CourseSchoolAccess> {
    return this.http.put<CourseSchoolAccess>(`${this.base}/courses/${courseId}/school-access`, {
      schoolEligible,
      gradeLevelIds,
    });
  }
}
