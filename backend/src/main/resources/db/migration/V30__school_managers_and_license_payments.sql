-- Module « Écoles » (étape 2) : gestionnaire d'école, essai gratuit et paiement en ligne des licences.

-- Rôle du gestionnaire d'école (accordé à l'inscription de l'école ou par l'administration).
INSERT INTO roles (name) VALUES ('SCHOOL_ADMIN');

-- Un gestionnaire par école, et une école au plus par gestionnaire.
ALTER TABLE schools ADD COLUMN manager_user_id BIGINT UNIQUE REFERENCES users (id) ON DELETE SET NULL;

-- Origine d'une licence : saisie admin, paiement en ligne, ou essai gratuit (une fois par école).
ALTER TABLE school_licenses DROP CONSTRAINT school_licenses_source_check;
ALTER TABLE school_licenses ADD CONSTRAINT school_licenses_source_check
    CHECK (source IN ('MANUAL', 'PAYMENT', 'TRIAL'));
-- Licence créée par un paiement : un paiement ne crée qu'une licence (confirmation Stripe reçue deux fois).
ALTER TABLE school_licenses ADD COLUMN payment_id BIGINT UNIQUE REFERENCES payments (id) ON DELETE SET NULL;

-- Paiement d'une licence : rattaché à l'école (par id, sans dépendance du module payment vers school) ; la
-- formule, les places et la durée achetées sont recopiées pour que la licence corresponde exactement au paiement,
-- même si l'administration modifie la formule entre-temps. billed_to : nom de l'école sur la facture.
ALTER TABLE payments DROP CONSTRAINT payments_kind_check;
ALTER TABLE payments ADD CONSTRAINT payments_kind_check CHECK (kind IN ('COURSE', 'SUBSCRIPTION', 'SCHOOL_LICENSE'));
ALTER TABLE payments DROP CONSTRAINT chk_payments_kind_course;
ALTER TABLE payments ADD CONSTRAINT chk_payments_kind_course
    CHECK ((kind = 'COURSE' AND course_id IS NOT NULL) OR (kind <> 'COURSE' AND course_id IS NULL));
ALTER TABLE payments
    ADD COLUMN school_id         BIGINT,
    ADD COLUMN license_plan_code VARCHAR(20),
    ADD COLUMN license_seats     INT,
    ADD COLUMN license_days      INT,
    ADD COLUMN billed_to         VARCHAR(255);
ALTER TABLE payments ADD CONSTRAINT chk_payments_school_license
    CHECK (kind <> 'SCHOOL_LICENSE'
        OR (school_id IS NOT NULL AND license_plan_code IS NOT NULL AND license_seats > 0 AND license_days > 0));
