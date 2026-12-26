-- Module « Témoignages » : un témoignage par compte sur la plateforme Omnia, validé par l'admin avant publication.
CREATE TABLE testimonials (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT       NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    audience         VARCHAR(12)  NOT NULL CHECK (audience IN ('LEARNER', 'INSTRUCTOR', 'SCHOOL')),
    body             VARCHAR(600) NOT NULL,
    stars            SMALLINT     NOT NULL CHECK (stars BETWEEN 1 AND 5),
    language         VARCHAR(2)   NOT NULL,
    consent_at       TIMESTAMPTZ  NOT NULL,
    video_key        VARCHAR(255),
    video_type       VARCHAR(50),
    status           VARCHAR(10)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    rejection_reason VARCHAR(500),
    featured         BOOLEAN      NOT NULL DEFAULT FALSE,
    position         INT          NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    reviewed_at      TIMESTAMPTZ,
    reviewed_by      BIGINT       REFERENCES users (id) ON DELETE SET NULL
);
CREATE INDEX idx_testimonials_status ON testimonials (status);

-- Invitation à témoigner : une seule fois par compte (premier certificat, premier cours publié, première licence)
CREATE TABLE testimonial_invitations (
    user_id  BIGINT      PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    audience VARCHAR(12) NOT NULL,
    sent_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
