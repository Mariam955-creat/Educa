-- Panier : un seul paiement chez le prestataire peut couvrir plusieurs cours. Chaque cours garde sa ligne dans
-- payments (donc sa facture) ; ces lignes partagent la même référence. NULLS NOT DISTINCT : un abonnement
-- (course_id nul) reste unique par référence.

ALTER TABLE payments DROP CONSTRAINT payments_provider_provider_reference_key;
ALTER TABLE payments ADD CONSTRAINT uq_payments_reference_course
    UNIQUE NULLS NOT DISTINCT (provider, provider_reference, course_id);
