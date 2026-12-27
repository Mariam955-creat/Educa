import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../api';
import { CourseSchoolAccess, GradeLevel, Page } from '../courses/course.models';
import {
  AdminLicense,
  CreateLicenseValue,
  LicensePhase,
  LicenseTransfer,
  LicenseTransferStatus,
  LicenseRegistrySummary,
  LicensePlan,
  MySchool,
  SchoolCourses,
  SchoolDashboard,
  StudentCourse,
  Student,
  StudentCredential,
  StudentImportResult,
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

  // --- élève ---

  /** Cours de l'élève connecté (niveau, licence de son école). */
  myCourses(displayLanguage: string): Observable<SchoolCourses> {
    return this.http.get<SchoolCourses>(`${this.base}/me/school-courses`, { params: new HttpParams().set('displayLanguage', displayLanguage) });
  }

  // --- élèves (gestionnaire) ---

  dashboard(): Observable<SchoolDashboard> {
    return this.http.get<SchoolDashboard>(`${this.base}/me/school/dashboard`);
  }

  studentCourses(id: number): Observable<StudentCourse[]> {
    return this.http.get<StudentCourse[]>(`${this.base}/me/school/students/${id}/courses`);
  }

  students(filter: { q?: string; gradeLevelId?: number | null; active?: boolean | null }, page = 0, size = 50): Observable<Page<Student>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (filter.q) params = params.set('q', filter.q);
    if (filter.gradeLevelId != null) params = params.set('gradeLevelId', filter.gradeLevelId);
    if (filter.active != null) params = params.set('active', filter.active);
    return this.http.get<Page<Student>>(`${this.base}/me/school/students`, { params });
  }

  createStudent(body: { fullName: string; gradeLevelId: number; matricule?: string }): Observable<StudentCredential> {
    return this.http.post<StudentCredential>(`${this.base}/me/school/students`, body);
  }

  importStudents(file: File): Observable<StudentImportResult> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<StudentImportResult>(`${this.base}/me/school/students/import`, form);
  }

  updateStudent(id: number, body: { fullName?: string; gradeLevelId?: number; active?: boolean; suspended?: boolean; suspensionReason?: string }): Observable<Student> {
    return this.http.patch<Student>(`${this.base}/me/school/students/${id}`, body);
  }

  resetStudentPassword(id: number): Observable<StudentCredential> {
    return this.http.post<StudentCredential>(`${this.base}/me/school/students/${id}/reset-password`, {});
  }

  /** Fiches PDF des identifiants : les mots de passe provisoires reçus sont renvoyés pour l'impression. */
  credentialsPdf(credentials: StudentCredential[], lang: string): Observable<Blob> {
    const body = { students: credentials.map((c) => ({ id: c.student.id, password: c.password })) };
    return this.http.post(`${this.base}/me/school/students/credentials-pdf`, body, {
      params: new HttpParams().set('lang', lang),
      responseType: 'blob',
    });
  }

  // --- écoles et licences (admin) ---

  setManager(schoolId: number, email: string): Observable<SchoolDetail> {
    return this.http.put<SchoolDetail>(`${this.base}/admin/schools/${schoolId}/manager`, { email });
  }


  /** Passation : la gestion de l'école passe à un autre compte. */
  handOver(email: string, password: string): Observable<void> {
    return this.http.post<void>(`${this.base}/me/school/handover`, { email, password });
  }

  /** Dernière demande de transfert de licence de l'école (null s'il n'y en a pas). */
  myLicenseTransfer(): Observable<LicenseTransfer | null> {
    return this.http.get<LicenseTransfer | null>(`${this.base}/me/school/license-transfer`);
  }

  requestLicenseTransfer(targetCode: string, reason: string): Observable<LicenseTransfer> {
    return this.http.post<LicenseTransfer>(`${this.base}/me/school/license-transfer`, { targetCode, reason });
  }

  cancelLicenseTransfer(): Observable<void> {
    return this.http.delete<void>(`${this.base}/me/school/license-transfer`);
  }

  licenseTransfers(status: LicenseTransferStatus | null): Observable<LicenseTransfer[]> {
    const params = status ? new HttpParams().set('status', status) : undefined;
    return this.http.get<LicenseTransfer[]>(`${this.base}/admin/license-transfers`, { params });
  }

  approveLicenseTransfer(id: number): Observable<LicenseTransfer> {
    return this.http.post<LicenseTransfer>(`${this.base}/admin/license-transfers/${id}/approve`, {});
  }

  rejectLicenseTransfer(id: number, reason: string): Observable<LicenseTransfer> {
    return this.http.post<LicenseTransfer>(`${this.base}/admin/license-transfers/${id}/reject`, { reason });
  }

  /** Registre des licences (administration). */
  licenses(phase: LicensePhase | null, q = '', page = 0, size = 20): Observable<Page<AdminLicense>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (phase) params = params.set('phase', phase);
    if (q.trim()) params = params.set('q', q.trim());
    return this.http.get<Page<AdminLicense>>(`${this.base}/admin/licenses`, { params });
  }

  licenseSummary(): Observable<LicenseRegistrySummary> {
    return this.http.get<LicenseRegistrySummary>(`${this.base}/admin/licenses/summary`);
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
