-- Choix du membre : recevoir aussi les décisions par email (les notifications dans l'application restent).
ALTER TABLE users ADD COLUMN email_notifications BOOLEAN NOT NULL DEFAULT TRUE;
