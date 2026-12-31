ALTER TABLE utilisateur ADD COLUMN photo TEXT, ADD COLUMN adresse TEXT,
    ADD COLUMN bloque_jusqua TIMESTAMPTZ;
ALTER TABLE vehicule ADD COLUMN marque TEXT, ADD COLUMN modele TEXT, ADD COLUMN boite TEXT,
    ADD COLUMN categorie TEXT, ADD COLUMN kilometrage INTEGER CHECK (kilometrage >= 0),
    ADD COLUMN etat TEXT NOT NULL DEFAULT 'SERVICE' CHECK (etat IN ('SERVICE','MAINTENANCE','HORS_SERVICE'));

CREATE TABLE parametre (cle TEXT PRIMARY KEY, valeur JSONB NOT NULL);
CREATE TABLE permission_role (role TEXT, permission TEXT, PRIMARY KEY(role, permission));
CREATE TABLE habilitation (
    moniteur_id BIGINT REFERENCES moniteur, categorie TEXT, PRIMARY KEY(moniteur_id, categorie)
);
CREATE TABLE disponibilite (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    moniteur_id BIGINT NOT NULL REFERENCES moniteur,
    debut TIMESTAMP NOT NULL, fin TIMESTAMP NOT NULL CHECK (fin > debut),
    nature TEXT NOT NULL CHECK (nature IN ('TRAVAIL','CONGE','INDISPONIBLE')),
    statut TEXT NOT NULL CHECK (statut IN ('EN_ATTENTE','VALIDEE','REFUSEE')),
    valideur_id BIGINT REFERENCES utilisateur
);
CREATE INDEX horaires ON disponibilite(moniteur_id, debut);
CREATE TABLE entretien (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id BIGINT NOT NULL REFERENCES vehicule,
    nature TEXT NOT NULL, effectue_le DATE, echeance DATE, prochain_km INTEGER CHECK (prochain_km > 0),
    detail TEXT
);
CREATE INDEX maintenance ON entretien(vehicule_id, echeance) WHERE effectue_le IS NULL;
CREATE TABLE incident (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id BIGINT NOT NULL REFERENCES vehicule, auteur_id BIGINT NOT NULL REFERENCES utilisateur,
    description TEXT NOT NULL, grave BOOLEAN NOT NULL, photos JSONB,
    statut TEXT NOT NULL CHECK (statut IN ('DECLARE','EN_COURS','RESOLU')),
    signale_le TIMESTAMPTZ DEFAULT now() NOT NULL
);
CREATE INDEX pannes ON incident(vehicule_id) WHERE grave AND statut <> 'RESOLU';
CREATE VIEW flotte AS
    SELECT v.id, v.immatriculation, v.disponible AND v.etat = 'SERVICE'
        AND NOT EXISTS (SELECT FROM incident i WHERE i.vehicule_id=v.id AND i.grave AND i.statut <> 'RESOLU')
        AND NOT EXISTS (SELECT FROM entretien e WHERE e.vehicule_id=v.id AND e.effectue_le IS NULL
                         AND (e.echeance < CURRENT_DATE OR e.prochain_km <= v.kilometrage)) AS disponible
    FROM vehicule v;

CREATE TABLE document (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    eleve_id BIGINT NOT NULL REFERENCES eleve, lecon_id BIGINT, nature TEXT NOT NULL,
    statut TEXT NOT NULL CHECK (statut IN ('MANQUANT','RECU','VALIDE','EXPIRE')),
    reference_stockage TEXT, expiration DATE,
    FOREIGN KEY(lecon_id, eleve_id) REFERENCES reservation(id, eleve_id)
);
CREATE TABLE attente (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    eleve_id BIGINT NOT NULL REFERENCES eleve, creneau_id BIGINT NOT NULL REFERENCES creneau,
    inscrit_le TIMESTAMPTZ NOT NULL DEFAULT now(), priorite INTEGER NOT NULL DEFAULT 0,
    offre_jusqua TIMESTAMPTZ, UNIQUE(eleve_id, creneau_id)
);
CREATE INDEX file_attente ON attente(creneau_id, priorite DESC, inscrit_le);
CREATE TABLE avis (
    lecon_id BIGINT PRIMARY KEY REFERENCES reservation, note INTEGER NOT NULL CHECK (note BETWEEN 1 AND 5),
    commentaire TEXT
);
CREATE TABLE signalement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lecon_id BIGINT NOT NULL REFERENCES reservation, auteur_id BIGINT NOT NULL REFERENCES utilisateur,
    objet TEXT NOT NULL, statut TEXT NOT NULL
);
CREATE TABLE message (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auteur_id BIGINT NOT NULL REFERENCES utilisateur, destinataire_id BIGINT NOT NULL REFERENCES utilisateur,
    lecon_id BIGINT REFERENCES reservation, dossier_id BIGINT REFERENCES eleve,
    texte TEXT NOT NULL, envoi TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (num_nonnulls(lecon_id,dossier_id)=1)
);
CREATE TABLE preference (
    utilisateur_id BIGINT REFERENCES utilisateur, canal TEXT, active BOOLEAN NOT NULL,
    PRIMARY KEY(utilisateur_id, canal)
);
CREATE TABLE suivi (
    lecon_id BIGINT PRIMARY KEY REFERENCES reservation, consentement TIMESTAMPTZ, retrait TIMESTAMPTZ,
    km_depart INTEGER, km_fin INTEGER CHECK (km_fin >= km_depart),
    carburant_depart INTEGER CHECK (carburant_depart BETWEEN 0 AND 100),
    carburant_fin INTEGER CHECK (carburant_fin BETWEEN 0 AND 100),
    presence TIMESTAMPTZ, signature_ref TEXT
);
CREATE TABLE position_gps (
    lecon_id BIGINT REFERENCES suivi, instant TIMESTAMPTZ,
    latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    PRIMARY KEY(lecon_id, instant)
);
CREATE FUNCTION verifier_gps() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM 1 FROM suivi s JOIN reservation r ON r.id=s.lecon_id
    WHERE s.lecon_id=NEW.lecon_id AND s.retrait IS NULL AND s.consentement <= NEW.instant
      AND r.statut='EN_COURS' AND NEW.instant >= (r.debut_reel AT TIME ZONE 'Africa/Casablanca')
      AND NEW.instant <= clock_timestamp() FOR SHARE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Suivi GPS non autorisé' USING ERRCODE='23514'; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER gps BEFORE INSERT OR UPDATE ON position_gps FOR EACH ROW EXECUTE FUNCTION verifier_gps();

CREATE TABLE question (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    theme TEXT NOT NULL, difficulte INTEGER NOT NULL, enonce TEXT NOT NULL,
    image_ref TEXT, choix JSONB NOT NULL, correction JSONB NOT NULL, explication TEXT NOT NULL
);
CREATE TABLE examen (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    eleve_id BIGINT NOT NULL REFERENCES eleve, moniteur_id BIGINT REFERENCES moniteur,
    nature TEXT NOT NULL CHECK (nature IN ('CODE','CONDUITE','PRATIQUE')),
    debut TIMESTAMP NOT NULL, duree_minutes INTEGER CHECK (duree_minutes>0),
    seuil INTEGER CHECK (seuil BETWEEN 0 AND 100), score INTEGER CHECK (score BETWEEN 0 AND 100),
    admis BOOLEAN, observations TEXT, fautes TEXT
);
CREATE INDEX historique_examens ON examen(eleve_id, debut);
CREATE TABLE reponse (
    examen_id BIGINT REFERENCES examen, question_id BIGINT REFERENCES question,
    choix JSONB, correcte BOOLEAN, PRIMARY KEY(examen_id,question_id)
);
CREATE TABLE badge (
    eleve_id BIGINT REFERENCES eleve, code TEXT, obtenu_le DATE NOT NULL,
    PRIMARY KEY(eleve_id,code)
);
CREATE TABLE synchronisation (
    utilisateur_id BIGINT REFERENCES utilisateur, operation_id VARCHAR(80),
    resultat JSONB NOT NULL, traite_le TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(utilisateur_id,operation_id)
);
CREATE TABLE audit (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auteur_id BIGINT REFERENCES utilisateur, action TEXT NOT NULL, cible BIGINT NOT NULL,
    instant TIMESTAMPTZ NOT NULL DEFAULT now(), motif TEXT
);
CREATE INDEX journal ON audit(instant DESC);
CREATE FUNCTION tracer_mouvement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO audit(auteur_id,action,cible,motif) VALUES (NEW.auteur_id,NEW.nature,NEW.id,NEW.motif);
    RETURN NEW;
END $$;
CREATE TRIGGER journal_forfait AFTER INSERT ON mouvement FOR EACH ROW EXECUTE FUNCTION tracer_mouvement();

CREATE VIEW activite AS
    SELECT debut::date AS jour, moniteur_id, vehicule_id, statut, count(*) AS total,
           sum(extract(epoch FROM fin_reelle - debut_reel)/60) AS minutes_reelles
    FROM reservation GROUP BY 1,2,3,4;
