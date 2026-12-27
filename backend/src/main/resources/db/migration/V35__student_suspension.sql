-- Licences école : blocage d'un élève par son école (il garde sa place et sa progression).
ALTER TABLE school_students
    ADD COLUMN suspended         BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN suspension_reason VARCHAR(300),
    ADD COLUMN suspended_at      TIMESTAMPTZ;
