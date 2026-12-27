export type ContentType = 'VIDEO' | 'DOCUMENT' | 'TEXT';

export type CourseLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'ALL_LEVELS';
export const COURSE_LEVELS: CourseLevel[] = ['BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'ALL_LEVELS'];

export type CourseCategory =
  | 'DEVELOPMENT'
  | 'DATA'
  | 'NETWORK_SECURITY'
  | 'OFFICE'
  | 'LANGUAGES'
  | 'DESIGN'
  | 'BUSINESS'
  | 'OTHER';
export const COURSE_CATEGORIES: CourseCategory[] = [
  'DEVELOPMENT',
  'DATA',
  'NETWORK_SECURITY',
  'OFFICE',
  'LANGUAGES',
  'DESIGN',
  'BUSINESS',
  'OTHER',
];

/** Ordre du catalogue (`GET /courses?sort=`). */
export type CatalogSort = 'NEWEST' | 'POPULAR' | 'RATING' | 'PRICE_ASC' | 'PRICE_DESC';
export const CATALOG_SORTS: CatalogSort[] = ['NEWEST', 'POPULAR', 'RATING', 'PRICE_ASC', 'PRICE_DESC'];

/** Filtres du catalogue public ; un champ absent = pas de filtre. */
export interface CatalogFilters {
  q?: string;
  language?: string;
  category?: CourseCategory;
  level?: CourseLevel;
  /** Prix maximal, comparé au prix payé (promotion comprise). */
  maxPrice?: number;
  /** Note moyenne minimale sur 5 ; exclut les cours sans note. */
  minRating?: number;
  /** Seulement les cours en promotion. */
  promo?: boolean;
  /** Seulement les cours de ce formateur. */
  instructorId?: number;
  sort?: CatalogSort;
}

/** Promotion (prix barré) et vidéo de démo, communes au résumé et au détail d'un cours. */
export interface CourseOffer {
  /** Prix promotionnel configuré ; ne s'applique que si `promoActive`. */
  promoPrice?: number;
  /** Fin de la promotion (ISO), absente = sans date de fin. */
  promoEndsAt?: string;
  promoActive: boolean;
  /** URL de la vidéo de démo (chemin API), absente si le formateur n'en a pas mis. */
  previewVideoUrl?: string;
}

/** Réduction affichée sur un badge : « -50 % ». */
export function discountPercent(price: number, promoPrice: number): number {
  return Math.round((1 - promoPrice / price) * 100);
}

/** Champs de présentation communs au résumé et au détail d'un cours. */
export interface CoursePresentation {
  subtitle?: string;
  category?: CourseCategory;
  level?: CourseLevel;
  durationHours?: number;
}

/** Validation d'un cours par l'administration avant publication. */
export type CourseReviewStatus = 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED';

export interface CourseReview {
  reviewStatus: CourseReviewStatus;
  /** Motif du dernier refus (renvoyé au propriétaire et aux admins seulement). */
  reviewReason: string | null;
  submittedAt: string | null;
}

export interface CourseSummary extends CoursePresentation, CourseOffer, CourseReview {
  id: number;
  slug: string;
  title: string;
  description?: string;
  language: string;
  published: boolean;
  instructorName: string;
  chapterCount: number;
  price: number;
  /** URL de l'image de couverture (chemin API), absente si le formateur n'en a pas mis. */
  coverImageUrl?: string;
  learnerCount: number;
  /** Note moyenne sur 5, absente tant que personne n'a noté. */
  averageRating?: number;
  ratingCount: number;
}

export interface ContentItem {
  id: number;
  type: ContentType;
  title: string;
  position: number;
  textBody?: string;
  fileName?: string;
  mimeType?: string;
  /** Document de la leçon. */
  hasFile: boolean;
  hasVideo: boolean;
  videoName?: string;
  hasImage: boolean;
  imageCaption?: string;
  exerciseBody?: string;
  exerciseSolution?: string;
}

/** Fichiers facultatifs d'une leçon. */
export type LessonFile = 'video' | 'document' | 'image';

export interface ChapterItem {
  id: number;
  title: string;
  position: number;
  contents: ContentItem[];
}

export interface CourseDetail extends CoursePresentation, CourseOffer, CourseReview {
  id: number;
  slug: string;
  title: string;
  description?: string;
  language: string;
  published: boolean;
  instructorName: string;
  controlWeight: number;
  examWeight: number;
  passThreshold: number;
  contentsVisible: boolean;
  chapters: ChapterItem[];
  price: number;
  objectives: string[];
  prerequisites: string[];
  targetAudience?: string;
  instructorId: number;
  instructorHeadline?: string;
  instructorBio?: string;
  instructorPhotoUrl?: string;
  /** URL de l'image de couverture (chemin API), absente si le formateur n'en a pas mis. */
  coverImageUrl?: string;
  learnerCount: number;
  /** Note moyenne sur 5, absente tant que personne n'a noté. */
  averageRating?: number;
  ratingCount: number;
}

export interface CourseRating {
  average?: number;
  count: number;
  myStars?: number;
  myComment?: string;
  enrolled: boolean;
  progressPercent: number;
  /** Progression minimale (%) pour noter le cours. */
  requiredProgress: number;
  canRate: boolean;
}

export interface CourseReview {
  id: number;
  authorName: string;
  stars: number;
  comment: string;
  updatedAt: string;
}

export interface MyReview {
  id: number;
  courseId: number;
  courseTitle: string;
  courseSlug: string;
  stars: number;
  /** Absent pour une note sans avis écrit. */
  comment: string | null;
  updatedAt: string;
}

/** Cours à la corbeille. `learnerCount > 0` : suppression définitive impossible (inscrits). */
export interface TrashedCourse {
  id: number;
  title: string;
  instructorName: string;
  coverImageUrl?: string;
  learnerCount: number;
  deletedAt: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Enrollment {
  courseId: number;
  courseSlug: string;
  courseTitle: string;
  status: string;
  totalContents: number;
  completedContents: number;
  progressPercent: number;
  enrolledAt: string;
}

export interface CourseProgress {
  courseId: number;
  totalContents: number;
  completedContents: number;
  progressPercent: number;
  completedContentIds: number[];
}

export interface CourseFormValue extends CoursePresentation {
  promoPrice?: number;
  promoEndsAt?: string;
  title: string;
  description?: string;
  language: string;
  price: number;
  objectives: string[];
  prerequisites: string[];
  targetAudience?: string;
  controlWeight: number;
  examWeight: number;
  passThreshold: number;
}

export interface ChapterFormValue {
  title: string;
  position: number;
}

export interface ContentFormValue {
  type?: ContentType;
  title: string;
  position: number;
  textBody?: string;
  imageCaption?: string;
  exerciseBody?: string;
  exerciseSolution?: string;
}

export interface ChapterTranslationItem {
  chapterId: number;
  originalTitle: string;
  translatedTitle?: string;
}

export interface CourseTranslationEdit {
  languageCode: string;
  courseTitle?: string;
  courseDescription?: string;
  chapters: ChapterTranslationItem[];
}

export interface ChapterTranslationInput {
  chapterId: number;
  title?: string;
}

export interface UpdateCourseTranslationRequest {
  courseTitle: string;
  courseDescription?: string;
  chapters: ChapterTranslationInput[];
}

/** Niveau scolaire (6e, Terminale, Licence 1…) ; libellé traduit par son code, sinon {@code name}. */
export interface GradeLevel {
  id: number;
  code: string;
  name: string;
  position: number;
  active: boolean;
}

/** Ouverture d'un cours aux licences école : proposée par le formateur, confirmée par l'administration. */
export interface CourseSchoolAccess {
  courseId: number;
  slug: string;
  title: string;
  instructorName: string;
  schoolEligible: boolean;
  confirmed: boolean;
  gradeLevels: GradeLevel[];
}
