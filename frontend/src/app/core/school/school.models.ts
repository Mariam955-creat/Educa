import { CourseSummary, GradeLevel } from '../courses/course.models';

/** Formule des licences école (Essai, Classe, Établissement, Campus) ; libellé traduit par son code. */
export interface LicensePlan {
  id: number;
  code: string;
  seats: number;
  durationDays: number;
  price: number;
  trial: boolean;
  active: boolean;
  position: number;
}

export type SchoolStatus = 'ACTIVE' | 'SUSPENDED';
export type LicenseStatus = 'ACTIVE' | 'SUSPENDED';
export type LicenseSource = 'MANUAL' | 'PAYMENT' | 'TRIAL' | 'TRANSFER';

export interface SchoolLicense {
  id: number;
  /** Formule reprise ; {@code null} : licence sur mesure. */
  planCode: string | null;
  seats: number;
  startsAt: string;
  endsAt: string;
  price: number;
  status: LicenseStatus;
  source: LicenseSource;
  note: string | null;
  /** Donne accès aux cours maintenant. */
  current: boolean;
  createdAt: string;
}

export interface SchoolSummary {
  id: number;
  name: string;
  code: string;
  city: string | null;
  country: string | null;
  status: SchoolStatus;
  currentLicense: SchoolLicense | null;
  createdAt: string;
}

export interface SchoolDetail extends SchoolSummary {
  contactEmail: string | null;
  phone: string | null;
  /** Gestionnaire de l'école ({@code null} si aucun). */
  managerName: string | null;
  managerEmail: string | null;
  licenses: SchoolLicense[];
}

/** École du gestionnaire connecté ; l'essai gratuit n'est possible que pour une école sans licence. */
export interface MySchool {
  school: SchoolDetail;
  trialAvailable: boolean;
  /** Élèves actifs : chacun occupe une place de la licence en cours. */
  usedSeats: number;
}

/** Élève vu par le gestionnaire ; `passwordPending` : mot de passe provisoire pas encore changé. */
export interface Student {
  id: number;
  fullName: string;
  username: string;
  matricule: string;
  gradeLevel: GradeLevel | null;
  active: boolean;
  passwordPending: boolean;
  createdAt: string;
  courses: number;
  averageProgress: number;
  certificates: number;
  /** Bloqué par l'école : place et progression gardées, connexion refusée. */
  suspended: boolean;
  /** Motif du blocage, visible seulement par l'école. */
  suspensionReason: string | null;
  suspendedAt: string | null;
}

/** Cours suivi par un élève (suivi du gestionnaire). */
export interface StudentCourse {
  courseId: number;
  slug: string;
  title: string;
  progressPercent: number;
  completed: boolean;
  certified: boolean;
  enrolledAt: string;
}

/** Tableau de bord de l'école (élèves actifs). */
export interface SchoolDashboard {
  students: number;
  signedIn: number;
  enrollments: number;
  completed: number;
  certificates: number;
  averageProgress: number;
  levels: { level: GradeLevel; students: number; enrollments: number; averageProgress: number; certificates: number }[];
  courses: { courseId: number; slug: string; title: string; enrollments: number; averageProgress: number; certificates: number }[];
}

/** Élève créé ou réinitialisé, avec son mot de passe provisoire (montré une seule fois). */
export interface StudentCredential {
  student: Student;
  password: string;
}

/** Cours d'un élève d'école : ceux de son niveau, inclus dans la licence. */
export interface SchoolCourses {
  schoolName: string;
  gradeLevel: GradeLevel | null;
  licenseActive: boolean;
  licenseEndsAt: string | null;
  courses: CourseSummary[];
}

export interface StudentImportResult {
  created: StudentCredential[];
  /** Ligne 0 : le fichier entier. Avec des erreurs, aucun élève n'est créé. */
  errors: { line: number; message: string }[];
}

export interface SchoolFormValue {
  name: string;
  code?: string;
  city: string;
  country: string;
  contactEmail: string;
  phone: string;
}

export interface CreateLicenseValue {
  planCode?: string;
  seats?: number;
  durationDays?: number;
  startsAt?: string;
  price?: number;
  note?: string;
}

export interface UpdateLicenseValue {
  status?: LicenseStatus;
  endsAt?: string;
  seats?: number;
}

export interface UpdateLicensePlanValue {
  seats?: number;
  durationDays?: number;
  price?: number;
  active?: boolean;
}

/** Situation d'une licence dans le registre de l'administration. */
export type LicensePhase = 'CURRENT' | 'EXPIRING' | 'UPCOMING' | 'RENEWED' | 'LAPSED' | 'SUSPENDED';

export interface AdminLicense {
  id: number;
  schoolId: number;
  schoolName: string;
  schoolCode: string;
  planCode: string | null;
  seats: number;
  usedSeats: number;
  startsAt: string;
  endsAt: string;
  daysLeft: number;
  price: number;
  source: LicenseSource;
  phase: LicensePhase;
}

export interface LicenseRegistrySummary {
  schoolsWithLicense: number;
  expiringSoon: number;
  lapsedSchools: number;
  upcoming: number;
  seatsSold: number;
  seatsUsed: number;
  revenue12Months: number;
}

export type LicenseTransferStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

/** Demande de transfert de la licence en cours vers une autre école. */
export interface LicenseTransfer {
  id: number;
  fromSchoolId: number;
  fromSchoolName: string;
  fromSchoolCode: string;
  toSchoolId: number;
  toSchoolName: string;
  toSchoolCode: string;
  seats: number;
  licenseEndsAt: string;
  reason: string | null;
  status: LicenseTransferStatus;
  adminReason: string | null;
  createdAt: string;
  decidedAt: string | null;
}
