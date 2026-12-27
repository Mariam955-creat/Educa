-- Traductions automatiques (DeepL) des contenus saisis : une ligne par texte, champ et langue cible.
-- source_hash = SHA-256 du texte d'origine traduit : si le texte change, la traduction est périmée et refaite.
CREATE TABLE machine_translations (
    id           BIGSERIAL PRIMARY KEY,
    entity_type  VARCHAR(30)  NOT NULL,
    entity_id    BIGINT       NOT NULL,
    field        VARCHAR(40)  NOT NULL,
    lang         VARCHAR(2)   NOT NULL,
    source_hash  CHAR(64)     NOT NULL,
    text         TEXT         NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_machine_translation UNIQUE (entity_type, entity_id, field, lang)
);
CREATE INDEX idx_machine_translations_lookup ON machine_translations (entity_type, lang, entity_id);
