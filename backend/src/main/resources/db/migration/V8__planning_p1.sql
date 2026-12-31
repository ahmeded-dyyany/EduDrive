-- Compléments du planning. Les migrations déjà appliquées conservent leurs sommes de contrôle.
ALTER TABLE utilisateur ADD COLUMN suspendu BOOLEAN NOT NULL DEFAULT false,
    ADD CHECK (NOT (actif AND suspendu));
ALTER TABLE identite_externe ADD UNIQUE (utilisateur_id, fournisseur);
ALTER TABLE vehicule ADD COLUMN carburant INTEGER NOT NULL DEFAULT 100 CHECK (carburant BETWEEN 0 AND 100);
ALTER TABLE disponibilite ADD COLUMN motif TEXT NOT NULL DEFAULT '';
ALTER TABLE avis ADD COLUMN moniteur INTEGER CHECK (moniteur BETWEEN 1 AND 5);
ALTER TABLE signalement ADD COLUMN vehicule_id BIGINT REFERENCES vehicule,
    ADD COLUMN nature TEXT, ADD COLUMN gravite TEXT CHECK (gravite IN ('FAIBLE','MOYENNE','GRAVE'));
ALTER TABLE suivi ADD COLUMN code_presence VARCHAR(40), ADD COLUMN expiration TIMESTAMP;
ALTER TABLE entretien ADD COLUMN regle BOOLEAN NOT NULL DEFAULT false;
CREATE UNIQUE INDEX regle_entretien ON entretien (vehicule_id, nature) WHERE regle;

-- Le créneau publié par le secrétariat doit disposer d'un identifiant même hors démo.
CREATE SEQUENCE publication_creneau START WITH 1001;
SELECT setval('publication_creneau', greatest(1000, coalesce(max(id),0))) FROM creneau;
ALTER TABLE creneau ALTER COLUMN id SET DEFAULT nextval('publication_creneau');
ALTER SEQUENCE publication_creneau OWNED BY creneau.id;

CREATE TABLE rappel (
    lecon_id BIGINT REFERENCES reservation ON DELETE CASCADE,
    debut TIMESTAMP NOT NULL, heures INTEGER NOT NULL CHECK (heures IN (1,8)),
    PRIMARY KEY (lecon_id,debut,heures)
);
CREATE TABLE alerte (
    destinataire BIGINT REFERENCES utilisateur, cle VARCHAR(120),
    PRIMARY KEY (destinataire,cle)
);
CREATE TABLE note_privee (
    lecon_id BIGINT PRIMARY KEY REFERENCES reservation ON DELETE CASCADE,
    moniteur_id BIGINT NOT NULL REFERENCES moniteur, texte VARCHAR(2000) NOT NULL
);
CREATE TABLE blanc (
    lecon_id BIGINT PRIMARY KEY, eleve_id BIGINT NOT NULL,
    fautes INTEGER NOT NULL CHECK (fautes >= 0), observations VARCHAR(1000), reussi BOOLEAN NOT NULL,
    CHECK (NOT reussi OR fautes = 0),
    FOREIGN KEY (lecon_id,eleve_id) REFERENCES reservation(id,eleve_id) ON DELETE CASCADE
);
CREATE TABLE session_examen (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    debut TIMESTAMP NOT NULL, lieu VARCHAR(100) NOT NULL, capacite INTEGER NOT NULL CHECK (capacite > 0),
    UNIQUE(debut,lieu)
);
CREATE TABLE candidat (
    examen_id BIGINT REFERENCES session_examen, eleve_id BIGINT REFERENCES eleve,
    resultat VARCHAR(20) NOT NULL, PRIMARY KEY(examen_id,eleve_id)
);
