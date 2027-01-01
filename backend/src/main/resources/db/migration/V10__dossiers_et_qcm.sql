-- Les pièces restent privées et sont rattachées à leur dossier dans la même transaction.
ALTER TABLE utilisateur ADD COLUMN telephone VARCHAR(16), ADD COLUMN email VARCHAR(180);
ALTER TABLE eleve ADD COLUMN boite VARCHAR(16) CHECK (boite IN ('MANUELLE','AUTOMATIQUE'));
ALTER TABLE competence ADD COLUMN active BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE document ADD COLUMN contenu BYTEA, ADD COLUMN mime VARCHAR(40),
    ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
CREATE UNIQUE INDEX piece_par_dossier ON document (eleve_id, nature) WHERE lecon_id IS NULL;
CREATE TABLE photo_profil (
    utilisateur_id BIGINT PRIMARY KEY REFERENCES utilisateur,
    contenu BYTEA NOT NULL, mime VARCHAR(40) NOT NULL
);
CREATE TABLE qcm (
    id UUID PRIMARY KEY, examen_id BIGINT NOT NULL UNIQUE REFERENCES examen,
    mode TEXT NOT NULL CHECK (mode IN ('EXAMEN','ERREURS','THEMES_FAIBLES')),
    echeance TIMESTAMPTZ NOT NULL, sujet JSONB NOT NULL, corrige JSONB NOT NULL,
    termine_le TIMESTAMPTZ
);
CREATE INDEX qcm_echeance ON qcm(echeance) WHERE termine_le IS NULL;
ALTER TABLE question ADD COLUMN active BOOLEAN NOT NULL DEFAULT true;
INSERT INTO parametre (cle, valeur) VALUES
    ('qcm', '{"seuil":80,"secondesParQuestion":60}'),
    ('preparation', '{"competences":40,"heures":25,"regularite":10,"examens":25,"seuil":80,"objectifMinutes":1200}')
ON CONFLICT DO NOTHING;
CREATE UNIQUE INDEX demande_ouverte_compte ON demande_donnees(utilisateur_id, action) WHERE traitee_le IS NULL;
CREATE TABLE urgence_seance (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lecon_id BIGINT NOT NULL REFERENCES reservation, moniteur_id BIGINT NOT NULL REFERENCES moniteur,
    latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    instant TIMESTAMPTZ NOT NULL DEFAULT now(), prise_en_charge TIMESTAMPTZ,
    secretaire_id BIGINT REFERENCES utilisateur
);
CREATE UNIQUE INDEX urgence_ouverte ON urgence_seance(lecon_id) WHERE prise_en_charge IS NULL;
