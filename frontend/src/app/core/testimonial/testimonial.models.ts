export type TestimonialAudience = 'LEARNER' | 'INSTRUCTOR' | 'SCHOOL';
export type TestimonialStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** Auteur affiché (jamais d'email ni de téléphone). */
export interface TestimonialAuthor {
  fullName: string;
  headline: string | null;
  country: string | null;
  photoUrl: string | null;
  schoolName: string | null;
}

/** Témoignage publié. */
export interface Testimonial {
  id: number;
  audience: TestimonialAudience;
  body: string;
  stars: number;
  language: string;
  hasVideo: boolean;
  author: TestimonialAuthor;
  publishedAt: string;
}

export interface MyTestimonial {
  id: number;
  audience: TestimonialAudience;
  body: string;
  stars: number;
  language: string;
  hasVideo: boolean;
  status: TestimonialStatus;
  rejectionReason: string | null;
  updatedAt: string;
}

/** « Mon témoignage » : profils autorisés (vide = pas encore éligible) et témoignage actuel. */
export interface MyTestimonialState {
  allowedAudiences: TestimonialAudience[];
  testimonial: MyTestimonial | null;
}

export interface TestimonialRequest {
  audience: TestimonialAudience;
  body: string;
  stars: number;
  language: string;
  consent: boolean;
}

export interface AdminTestimonial {
  id: number;
  userId: number;
  audience: TestimonialAudience;
  body: string;
  stars: number;
  language: string;
  hasVideo: boolean;
  author: TestimonialAuthor;
  status: TestimonialStatus;
  rejectionReason: string | null;
  featured: boolean;
  position: number;
  createdAt: string;
  updatedAt: string;
}

export interface TestimonialSummary {
  average: number | null;
  count: number;
}
