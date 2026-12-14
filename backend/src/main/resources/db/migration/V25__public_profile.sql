-- Profil visible des autres membres connectés. Masqué par défaut ; celui d'un formateur est toujours visible.
ALTER TABLE users ADD COLUMN profile_public BOOLEAN NOT NULL DEFAULT FALSE;
