-- Leçons enrichies (version allégée, docs/10-structure-des-cours.md) : une leçon (table contents) peut porter
-- plusieurs supports facultatifs, choisis par le formateur — texte, vidéo, photo avec légende, document, exercice
-- avec correction — et un test de leçon. Les colonnes file_* deviennent l'emplacement « document ».

ALTER TABLE contents
    ADD COLUMN video_key         VARCHAR(500),
    ADD COLUMN video_name        VARCHAR(255),
    ADD COLUMN video_type        VARCHAR(100),
    ADD COLUMN image_key         VARCHAR(500),
    ADD COLUMN image_type        VARCHAR(100),
    ADD COLUMN image_caption     VARCHAR(300),
    ADD COLUMN exercise_body     TEXT,
    ADD COLUMN exercise_solution TEXT;

-- Les vidéos existantes passent dans l'emplacement vidéo (le fichier stocké ne bouge pas)
UPDATE contents
SET video_key  = file_key,
    video_name = file_name,
    video_type = mime_type,
    file_key   = NULL,
    file_name  = NULL,
    mime_type  = NULL
WHERE type = 'VIDEO'
  AND file_key IS NOT NULL;

-- Test de leçon : un quiz rattaché à une leçon (et à son chapitre), au plus un par leçon
ALTER TABLE quizzes
    ADD COLUMN content_id BIGINT REFERENCES contents (id) ON DELETE CASCADE;

ALTER TABLE quizzes DROP CONSTRAINT chk_quizzes_type;
ALTER TABLE quizzes
    ADD CONSTRAINT chk_quizzes_type CHECK (type IN ('CONTROL', 'FINAL_EXAM', 'LESSON_TEST'));

ALTER TABLE quizzes DROP CONSTRAINT chk_quizzes_control_has_chapter;
ALTER TABLE quizzes
    ADD CONSTRAINT chk_quizzes_attachment
        CHECK ((type = 'CONTROL' AND chapter_id IS NOT NULL AND content_id IS NULL)
            OR (type = 'LESSON_TEST' AND chapter_id IS NOT NULL AND content_id IS NOT NULL)
            OR (type = 'FINAL_EXAM' AND chapter_id IS NULL AND content_id IS NULL));

CREATE UNIQUE INDEX uq_quiz_test_per_lesson ON quizzes (content_id) WHERE type = 'LESSON_TEST';
