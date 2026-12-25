import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../api';
import { CourseSchoolAccess, GradeLevel, Page } from '../courses/course.models';
import {
  CreateLicenseValue,
  LicensePlan,
  MySchool,
  SchoolDetail,
  SchoolFormValue,
  SchoolSummary,
  SchoolStatus,
  UpdateLicensePlanValue,
  UpdateLicenseValue,
} from './school.models';

/** Licences école : formules, écoles et licences, niveaux scolaires, confirmation des cours ouverts aux écoles. */
@Injectable({ providedIn: 'root' })
export class SchoolApiService {
  private readonly http = inject(HttpClient);
  private readonly base = API_BASE_URL;

  // --- formules ---

  plans(): Observable<LicensePlan[]> {
    return this.http.get<LicensePlan[]>(`${this.base}/license-plans`);
  }

  adminPlans(): Observable<LicensePlan[]> {
    return this.http.get<LicensePlan[]>(`${this.base}/admin/license-plans`);
  }

  updatePlan(code: string, body: UpdateLicensePlanValue): Observable<LicensePlan> {
    return this.http.patch<LicensePlan>(`${this.base}/admin/license-plans/${code}`, body);
  }

  // --- espace du gestionnaire ---

  /** Inscrit une école : l'utilisateur connecté en devient le gestionnaire (rafraîchir la session ensuite). */
  registerSchool(body: SchoolFormValue): Observable<MySchool> {
    return this.http.post<MySchool>(`${this.base}/me/school`, body);
  }

  mySchool(): Observable<MySchool> {
    return this.http.get<MySchool>(`${this.base}/me/school`);
  }

  updateMySchool(body: Partial<SchoolFormValue>): Observable<MySchool> {
    return this.http.patch<MySchool>(`${this.base}/me/school`, body);
  }

  startTrial(): Observable<MySchool> {
    return this.http.post<MySchool>(`${this.base}/me/school/trial`, {});
  }

  checkoutLicense(planCode: string): Observable<{ checkoutUrl: string }> {
    return this.http.post<{ checkoutUrl: string }>(`${this.base}/me/school/checkout`, { planCode });
  }

  // --- écoles et licences (admin) ---

  setManager(schoolId: number, email: string): Observable<SchoolDetail> {
    return this.http.put<SchoolDetail>(`${this.base}/admin/schools/${schoolId}/manager`, { email });
  }


  schools(q = '', page = 0, size = 20): Observable<Page<SchoolSummary>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (q.trim()) params = params.set('q', q.trim());
    return this.http.get<Page<SchoolSummary>>(`${this.base}/admin/schools`, { params });
  }

  school(id: number): Observable<SchoolDetail> {
    return this.http.get<SchoolDetail>(`${this.base}/admin/schools/${id}`);
  }

  createSchool(body: SchoolFormValue): Observable<SchoolDetail> {
    return this.http.post<SchoolDetail>(`${this.base}/admin/schools`, body);
  }

  updateSchool(id: number, body: Partial<SchoolFormValue> & { status?: SchoolStatus }): Observable<SchoolDetail> {
    return this.http.patch<SchoolDetail>(`${this.base}/admin/schools/${id}`, body);
  }

  addLicense(schoolId: number, body: CreateLicenseValue): Observable<SchoolDetail> {
    return this.http.post<SchoolDetail>(`${this.base}/admin/schools/${schoolId}/licenses`, body);
  }

  updateLicense(id: number, body: UpdateLicenseValue): Observable<SchoolDetail> {
    return this.http.patch<SchoolDetail>(`${this.base}/admin/licenses/${id}`, body);
  }

  // --- niveaux scolaires (admin) ---

  adminGradeLevels(): Observable<GradeLevel[]> {
    return this.http.get<GradeLevel[]>(`${this.base}/admin/grade-levels`);
  }

  createGradeLevel(code: string, name: string): Observable<GradeLevel> {
    return this.http.post<GradeLevel>(`${this.base}/admin/grade-levels`, { code, name });
  }

  updateGradeLevel(id: number, body: { name?: string; position?: number; active?: boolean }): Observable<GradeLevel> {
    return this.http.patch<GradeLevel>(`${this.base}/admin/grade-levels/${id}`, body);
  }

  // --- cours ouverts aux écoles (admin) ---

  pendingSchoolAccess(page = 0, size = 20): Observable<Page<CourseSchoolAccess>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<Page<CourseSchoolAccess>>(`${this.base}/admin/school-access-reviews`, { params });
  }

  confirmSchoolAccess(courseId: number, gradeLevelIds?: number[]): Observable<CourseSchoolAccess> {
    return this.http.post<CourseSchoolAccess>(
      `${this.base}/admin/courses/${courseId}/school-access/confirm`,
      gradeLevelIds ? { gradeLevelIds } : {},
    );
  }
}
