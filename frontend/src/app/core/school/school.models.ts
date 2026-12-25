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
export type LicenseSource = 'MANUAL' | 'PAYMENT';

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
  licenses: SchoolLicense[];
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
