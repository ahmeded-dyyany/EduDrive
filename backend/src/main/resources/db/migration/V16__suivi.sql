ALTER TABLE signalement ADD COLUMN photo bytea, ADD COLUMN mime_photo text;
CREATE TABLE reparation (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    signalement_id bigint NOT NULL REFERENCES signalement ON DELETE CASCADE,
    auteur_id bigint NOT NULL REFERENCES utilisateur, description text NOT NULL,
    effectuee_le timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE lieu ADD COLUMN latitude double precision CHECK (latitude BETWEEN -90 AND 90),
    ADD COLUMN longitude double precision CHECK (longitude BETWEEN -180 AND 180),
    ADD CHECK ((latitude IS NULL)=(longitude IS NULL));

ALTER TABLE notification ADD COLUMN famille text NOT NULL DEFAULT 'GENERAL';
CREATE OR REPLACE FUNCTION preparer_push() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO envoi_push(notification_id,appareil_id)
    SELECT NEW.id,a.id FROM appareil a WHERE a.utilisateur_id=NEW.destinataire_id
    AND NOT EXISTS(SELECT FROM preference p WHERE p.utilisateur_id=a.utilisateur_id
        AND p.canal IN ('PUSH','PUSH_'||NEW.famille) AND NOT p.active);
    RETURN NEW;
END $$;
