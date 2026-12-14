-- Assistant pédagogique : conversation générale (orientation, méthode, fonctionnement de la plateforme),
-- en plus des conversations par cours. course_id vide = conversation générale.
ALTER TABLE chat_messages ALTER COLUMN course_id DROP NOT NULL;
