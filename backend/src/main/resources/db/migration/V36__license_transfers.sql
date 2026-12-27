-- Transfert d'une licence école vers une autre école (une école qui arrête), validé par l'administration.
CREATE TABLE license_transfers (
    id             BIGSERIAL PRIMARY KEY,
    license_id     BIGINT       NOT NULL REFERENCES school_licenses (id) ON DELETE CASCADE,
    from_school_id BIGINT       NOT NULL REFERENCES schools (id) ON DELETE CASCADE,
    to_school_id   BIGINT       NOT NULL REFERENCES schools (id) ON DELETE CASCADE,
    requested_by   BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    reason         VARCHAR(500),
    status         VARCHAR(10)  NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    admin_reason   VARCHAR(500),
    new_license_id BIGINT       REFERENCES school_licenses (id) ON DELETE SET NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    decided_at     TIMESTAMPTZ,
    CHECK (from_school_id <> to_school_id)
);
-- Une seule demande en attente par école
CREATE UNIQUE INDEX uq_license_transfer_pending ON license_transfers (from_school_id) WHERE status = 'PENDING';

-- Licence reçue par transfert
ALTER TABLE school_licenses DROP CONSTRAINT school_licenses_source_check;
ALTER TABLE school_licenses ADD CONSTRAINT school_licenses_source_check
    CHECK (source IN ('MANUAL', 'PAYMENT', 'TRIAL', 'TRANSFER'));
