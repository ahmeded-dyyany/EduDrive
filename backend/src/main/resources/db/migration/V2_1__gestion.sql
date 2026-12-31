CREATE VIEW offre AS
    SELECT c.id, c.debut, c.duree_minutes, c.type_lecon, c.moniteur_id, c.vehicule_id, c.lieu,
        c.valide AND u.actif AND NOT EXISTS (
            SELECT FROM disponibilite d WHERE d.moniteur_id=c.moniteur_id AND d.statut='VALIDEE'
            AND d.nature <> 'TRAVAIL' AND c.debut < d.fin
            AND d.debut < c.debut + c.duree_minutes * interval '1 minute'
        ) AS valide
    FROM creneau c JOIN utilisateur u ON u.id=c.moniteur_id;

ALTER TABLE modele ADD COLUMN version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    ADD UNIQUE(nom, version);
ALTER TABLE forfait ADD COLUMN modele_id BIGINT REFERENCES modele;
ALTER TABLE audit ADD COLUMN ip INET, ADD COLUMN avant JSONB, ADD COLUMN apres JSONB;
ALTER TABLE parametre ADD COLUMN effet DATE NOT NULL DEFAULT CURRENT_DATE;
ALTER TABLE disponibilite ADD COLUMN decide_le TIMESTAMPTZ;
ALTER TABLE reservation ADD COLUMN version BIGINT NOT NULL DEFAULT 0, ADD COLUMN motif TEXT;
CREATE FUNCTION transition_lecon() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.eleve_id,NEW.operation_id,NEW.creneau_reserve) IS DISTINCT FROM
       (OLD.eleve_id,OLD.operation_id,OLD.creneau_reserve)
       OR (NEW.creneau_id <> OLD.creneau_id AND OLD.statut <> 'CONFIRMEE')
       OR (NEW.statut <> OLD.statut AND NOT (
           (OLD.statut='CONFIRMEE' AND NEW.statut IN ('ANNULEE','EN_COURS','ABSENT'))
           OR (OLD.statut='EN_COURS' AND NEW.statut='TERMINEE')))
    THEN RAISE EXCEPTION 'Transition invalide' USING ERRCODE='23514'; END IF;
    NEW.version := OLD.version + 1;
    RETURN NEW;
END $$;
CREATE TRIGGER cycle BEFORE UPDATE ON reservation FOR EACH ROW EXECUTE FUNCTION transition_lecon();

CREATE TABLE role (nom VARCHAR(30) PRIMARY KEY);
INSERT INTO role VALUES ('ELEVE'),('MONITEUR'),('SECRETAIRE'),('ADMINISTRATEUR');
ALTER TABLE utilisateur ADD FOREIGN KEY(role) REFERENCES role;
CREATE TABLE permission (nom TEXT PRIMARY KEY);
ALTER TABLE permission_role ADD FOREIGN KEY(role) REFERENCES role, ADD FOREIGN KEY(permission) REFERENCES permission;
CREATE TABLE utilisateur_role (
    utilisateur_id BIGINT REFERENCES utilisateur, role VARCHAR(30) REFERENCES role,
    PRIMARY KEY(utilisateur_id,role)
);
CREATE FUNCTION role_principal() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO utilisateur_role VALUES(NEW.id,NEW.role) ON CONFLICT DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER affecter_role AFTER INSERT ON utilisateur FOR EACH ROW EXECUTE FUNCTION role_principal();

CREATE TABLE session_compte (
    id UUID PRIMARY KEY, utilisateur_id BIGINT NOT NULL REFERENCES utilisateur,
    empreinte TEXT NOT NULL UNIQUE, expiration TIMESTAMPTZ NOT NULL, revoquee_le TIMESTAMPTZ
);
CREATE TABLE verification (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, utilisateur_id BIGINT NOT NULL REFERENCES utilisateur,
    usage_code TEXT NOT NULL, empreinte TEXT NOT NULL, expiration TIMESTAMPTZ NOT NULL,
    utilise_le TIMESTAMPTZ, essais INTEGER NOT NULL DEFAULT 0 CHECK (essais >= 0)
);
CREATE TABLE identite_externe (
    fournisseur TEXT, sujet TEXT, utilisateur_id BIGINT NOT NULL REFERENCES utilisateur,
    PRIMARY KEY(fournisseur, sujet)
);
CREATE TABLE second_facteur (
    utilisateur_id BIGINT PRIMARY KEY REFERENCES utilisateur, reference_coffre TEXT NOT NULL, active_le TIMESTAMPTZ
);
CREATE TABLE demande_donnees (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, utilisateur_id BIGINT NOT NULL REFERENCES utilisateur,
    action TEXT NOT NULL CHECK (action IN ('EXPORT','SUPPRESSION')), demandee_le TIMESTAMPTZ NOT NULL DEFAULT now(),
    traitee_le TIMESTAMPTZ
);
CREATE TABLE auto_ecole (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, nom TEXT NOT NULL, adresse TEXT NOT NULL, horaires JSONB NOT NULL
);
CREATE TABLE lieu (
    nom VARCHAR(100) PRIMARY KEY, ecole_id BIGINT REFERENCES auto_ecole, capacite INTEGER CHECK (capacite > 0),
    adresse TEXT
);
CREATE TABLE categorie_permis (nom VARCHAR(20) PRIMARY KEY);
CREATE TABLE type_lecon (
    nom VARCHAR(50) PRIMARY KEY, categorie VARCHAR(20) REFERENCES categorie_permis
);
CREATE TABLE duree_autorisee (
    type_lecon VARCHAR(50) REFERENCES type_lecon, minutes INTEGER CHECK (minutes IN (30,60,90)),
    PRIMARY KEY(type_lecon,minutes)
);
ALTER TABLE creneau ADD FOREIGN KEY(type_lecon,duree_minutes) REFERENCES duree_autorisee,
    ADD FOREIGN KEY(lieu) REFERENCES lieu;
ALTER TABLE eleve ADD FOREIGN KEY(categorie) REFERENCES categorie_permis;
ALTER TABLE habilitation ADD FOREIGN KEY(categorie) REFERENCES categorie_permis;
ALTER TABLE vehicule ADD FOREIGN KEY(categorie) REFERENCES categorie_permis;
CREATE TABLE domaine (code VARCHAR(2) PRIMARY KEY, intitule TEXT NOT NULL);
INSERT INTO domaine VALUES ('D1','Maîtrise du véhicule'),('D2','Circulation normale'),
    ('D3','Conditions difficiles'),('D4','Conduite autonome et responsable');
ALTER TABLE competence ADD FOREIGN KEY(domaine) REFERENCES domaine;
CREATE TABLE offre_flash (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    attente_id BIGINT NOT NULL REFERENCES attente, echeance TIMESTAMPTZ NOT NULL
);
CREATE TABLE urgence (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lecon_id BIGINT NOT NULL REFERENCES reservation, instant TIMESTAMPTZ NOT NULL DEFAULT now(),
    point_gps TIMESTAMPTZ, FOREIGN KEY(lecon_id,point_gps) REFERENCES position_gps
);
CREATE VIEW progression AS
    SELECT r.eleve_id, c.domaine, r.debut::date AS jour, avg(e.niveau) AS moyenne
    FROM evaluation e JOIN competence c ON c.nom=e.competence JOIN reservation r ON r.id=e.lecon_id
    GROUP BY 1,2,3;
CREATE VIEW reussite AS
    SELECT nature, date_trunc('month',debut) AS mois, count(admis) AS resultats,
        avg(admis::integer)*100 AS pourcentage FROM examen GROUP BY 1,2;
