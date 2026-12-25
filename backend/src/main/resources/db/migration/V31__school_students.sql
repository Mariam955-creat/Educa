-- Module « Écoles » (étape 3) : comptes des élèves, créés par le gestionnaire de l'école.

-- Identifiant de connexion d'un compte élève (« CODE-MATRICULE », ex. LDK-0042) ; null pour les autres comptes.
-- Un compte élève n'a pas d'email réel : son email technique est « <identifiant>@eleves.omnia.invalid » (domaine
-- réservé .invalid, jamais utilisé pour un envoi).
ALTER TABLE users ADD COLUMN username VARCHAR(40) UNIQUE;
-- Mot de passe provisoire (création ou réinitialisation par l'école) : à changer à la prochaine connexion.
ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT false;

CREATE TABLE school_students (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id      BIGINT      NOT NULL REFERENCES schools (id) ON DELETE CASCADE,
    user_id        BIGINT      NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    matricule      VARCHAR(20) NOT NULL,
    grade_level_id BIGINT      NOT NULL REFERENCES grade_levels (id),
    -- Élève archivé : compte désactivé, place libérée ; réactivable si la licence a une place.
    active         BOOLEAN     NOT NULL DEFAULT true,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (school_id, matricule)
);
CREATE INDEX idx_school_students_school ON school_students (school_id, active);
