export type RoleName = 'LEARNER' | 'INSTRUCTOR' | 'ADMIN' | 'SCHOOL_ADMIN';

export interface User {
  id: number;
  email: string;
  fullName: string;
  preferredLanguage: string;
  roles: RoleName[];
  headline?: string;
  bio?: string;
  /** Code pays ISO 3166-1 alpha-2. */
  country?: string;
  phone?: string;
  photoUrl?: string;
  /** Profil visible des autres membres (celui d'un formateur l'est toujours). */
  profilePublic?: boolean;
  /** Recevoir aussi les notifications par email. */
  emailNotifications?: boolean;
  /** Identifiant d'un compte élève créé par une école (son email est alors technique). */
  username?: string | null;
  /** Mot de passe provisoire à changer avant de continuer. */
  mustChangePassword?: boolean;
}

/** Page de profil public d'un membre. */
export interface MemberProfile {
  id: number;
  fullName: string;
  headline?: string;
  bio?: string;
  photoUrl?: string;
  instructor: boolean;
  memberSince: string;
  /** `false` : la personne consulte son propre profil, masqué aux autres. */
  visible: boolean;
}

/** Mise à jour partielle du profil : un champ absent reste inchangé, une chaîne vide l'efface. */
export interface ProfileUpdate {
  fullName?: string;
  preferredLanguage?: string;
  headline?: string;
  bio?: string;
  country?: string;
  phone?: string;
  profilePublic?: boolean;
  emailNotifications?: boolean;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
  user: User;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
  preferredLanguage?: string;
  country?: string;
}
