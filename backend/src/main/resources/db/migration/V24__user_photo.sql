-- Photo de profil : clé de stockage (avatars/<uuid>.<ext>) et type MIME détecté.
ALTER TABLE users
    ADD COLUMN photo_key  VARCHAR(200) UNIQUE,
    ADD COLUMN photo_type VARCHAR(50);
