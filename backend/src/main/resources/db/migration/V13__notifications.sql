ALTER TABLE notification ADD COLUMN lue_le TIMESTAMPTZ;
CREATE TABLE appareil (
    id UUID PRIMARY KEY, utilisateur_id BIGINT NOT NULL REFERENCES utilisateur,
    jeton TEXT NOT NULL UNIQUE, inscrit_le TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE envoi_push (
    notification_id BIGINT REFERENCES notification ON DELETE CASCADE,
    appareil_id UUID REFERENCES appareil ON DELETE CASCADE,
    essais INTEGER NOT NULL DEFAULT 0, prochain_essai TIMESTAMPTZ NOT NULL DEFAULT now(),
    envoye_le TIMESTAMPTZ, PRIMARY KEY (notification_id,appareil_id)
);
CREATE INDEX envois_a_traiter ON envoi_push(prochain_essai) WHERE envoye_le IS NULL;

CREATE FUNCTION preparer_push() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO envoi_push (notification_id,appareil_id)
    SELECT NEW.id, a.id FROM appareil a
    WHERE a.utilisateur_id=NEW.destinataire_id AND NOT EXISTS (
        SELECT FROM preference p WHERE p.utilisateur_id=a.utilisateur_id AND p.canal='PUSH' AND NOT p.active
    );
    RETURN NEW;
END $$;
CREATE TRIGGER notification_push AFTER INSERT ON notification FOR EACH ROW EXECUTE FUNCTION preparer_push();
