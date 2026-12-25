-- Module « Écoles » (étape 1) : niveaux scolaires, cours ouverts aux écoles, formules, écoles et licences.

-- Niveaux scolaires : liste commune gérée par l'administration (distincte du niveau de difficulté d'un cours).
-- Le libellé affiché est traduit côté interface par son code quand une traduction existe, sinon « name ».
CREATE TABLE grade_levels (
    id         BIGSERIAL PRIMARY KEY,
    code       VARCHAR(20)  NOT NULL UNIQUE,
    name       VARCHAR(100) NOT NULL,
    position   INT          NOT NULL DEFAULT 0,
    active     BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO grade_levels (code, name, position) VALUES
    ('6E', '6e', 10), ('5E', '5e', 20), ('4E', '4e', 30), ('3E', '3e', 40),
    ('2NDE', 'Seconde', 50), ('1RE', 'Première', 60), ('TLE', 'Terminale', 70),
    ('L1', 'Licence 1', 80), ('L2', 'Licence 2', 90), ('L3', 'Licence 3', 100);

-- Cours ouverts aux écoles : le formateur coche « éligible » et propose des niveaux ;
-- l'administration confirme (school_access_confirmed) en validant le cours, ou plus tard.
ALTER TABLE courses
    ADD COLUMN school_eligible         BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN school_access_confirmed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE course_grade_levels (
    course_id      BIGINT NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    grade_level_id BIGINT NOT NULL REFERENCES grade_levels (id) ON DELETE CASCADE,
    PRIMARY KEY (course_id, grade_level_id)
);
CREATE INDEX idx_course_grade_levels_level ON course_grade_levels (grade_level_id);

-- Formules proposées aux écoles (prix et places modifiables par l'administration).
CREATE TABLE license_plans (
    id            BIGSERIAL PRIMARY KEY,
    code          VARCHAR(20)   NOT NULL UNIQUE,
    seats         INT           NOT NULL CHECK (seats > 0),
    duration_days INT           NOT NULL CHECK (duration_days > 0),
    price         NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    trial         BOOLEAN       NOT NULL DEFAULT FALSE,
    active        BOOLEAN       NOT NULL DEFAULT TRUE,
    position      INT           NOT NULL DEFAULT 0
);

INSERT INTO license_plans (code, seats, duration_days, price, trial, position) VALUES
    ('TRIAL',  20,   30,  0,       TRUE,  10),
    ('CLASS',  50,   365, 149.00,  FALSE, 20),
    ('SCHOOL', 200,  365, 449.00,  FALSE, 30),
    ('CAMPUS', 1000, 365, 1490.00, FALSE, 40);

CREATE TABLE schools (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(200) NOT NULL,
    code          VARCHAR(10)  NOT NULL UNIQUE,
    city          VARCHAR(100),
    country       VARCHAR(100),
    contact_email VARCHAR(255),
    phone         VARCHAR(40),
    status        VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Licence : période et nombre de places ; « plan_id » renseigné si elle reprend une formule.
CREATE TABLE school_licenses (
    id         BIGSERIAL PRIMARY KEY,
    school_id  BIGINT         NOT NULL REFERENCES schools (id) ON DELETE CASCADE,
    plan_id    BIGINT         REFERENCES license_plans (id) ON DELETE SET NULL,
    seats      INT            NOT NULL CHECK (seats > 0),
    starts_at  TIMESTAMPTZ    NOT NULL,
    ends_at    TIMESTAMPTZ    NOT NULL,
    price      NUMERIC(10, 2) NOT NULL DEFAULT 0 CHECK (price >= 0),
    status     VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    source     VARCHAR(10)    NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'PAYMENT')),
    note       VARCHAR(500),
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);
CREATE INDEX idx_school_licenses_school ON school_licenses (school_id, ends_at);
