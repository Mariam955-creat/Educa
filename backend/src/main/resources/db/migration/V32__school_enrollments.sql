-- Module « Écoles » (étape 4) : inscription d'un élève grâce à la licence de son école. Comme pour l'abonnement,
-- l'accès au contenu s'arrête avec la licence ; la progression et les certificats déjà obtenus restent acquis.
ALTER TABLE enrollments ADD COLUMN via_school BOOLEAN NOT NULL DEFAULT false;
