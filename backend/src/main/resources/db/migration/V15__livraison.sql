ALTER TABLE second_facteur ADD COLUMN derniere_periode bigint NOT NULL DEFAULT -1,
    ADD COLUMN nouvelle_cle text, ADD COLUMN expiration timestamptz;

CREATE TABLE limite_auth (
    action text NOT NULL, identifiant text NOT NULL, fin timestamptz NOT NULL,
    nombre integer NOT NULL, PRIMARY KEY(action,identifiant)
);
CREATE INDEX limite_auth_fin ON limite_auth(fin);

CREATE TABLE place_flash (
    creneau_id bigint REFERENCES creneau ON DELETE CASCADE,
    eleve_id bigint REFERENCES eleve ON DELETE CASCADE,
    expiration timestamptz NOT NULL, PRIMARY KEY(creneau_id,eleve_id)
);

ALTER TABLE reservation DROP CONSTRAINT reservation_statut_check;
ALTER TABLE reservation ADD CONSTRAINT reservation_statut_check CHECK
    (statut IN ('DEMANDEE','PLANIFIEE','CONFIRMEE','EN_COURS','TERMINEE','ANNULEE','ABSENT'));

CREATE OR REPLACE FUNCTION transition_lecon() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.eleve_id,NEW.operation_id,NEW.creneau_reserve) IS DISTINCT FROM
       (OLD.eleve_id,OLD.operation_id,OLD.creneau_reserve)
       OR (NEW.creneau_id <> OLD.creneau_id AND OLD.statut <> 'CONFIRMEE')
       OR (NEW.statut <> OLD.statut AND NOT (
           (OLD.statut='DEMANDEE' AND NEW.statut IN ('PLANIFIEE','ANNULEE'))
           OR (OLD.statut='PLANIFIEE' AND NEW.statut IN ('CONFIRMEE','ANNULEE'))
           OR (OLD.statut='CONFIRMEE' AND NEW.statut IN ('ANNULEE','EN_COURS','ABSENT'))
           OR (OLD.statut='EN_COURS' AND NEW.statut='TERMINEE')))
    THEN RAISE EXCEPTION 'Transition invalide' USING ERRCODE='23514'; END IF;
    -- La confirmation automatique conserve la révision initiale attendue par Flutter.
    NEW.version := OLD.version + CASE WHEN OLD.statut IN ('DEMANDEE','PLANIFIEE') THEN 0 ELSE 1 END;
    RETURN NEW;
END $$;

CREATE TABLE historique_lecon (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lecon_id bigint NOT NULL REFERENCES reservation ON DELETE CASCADE,
    statut text NOT NULL, instant timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX historique_par_lecon ON historique_lecon(lecon_id,id);
CREATE FUNCTION suivre_lecon() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP='INSERT' OR OLD.statut IS DISTINCT FROM NEW.statut THEN
        INSERT INTO historique_lecon(lecon_id,statut) VALUES(NEW.id,NEW.statut);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER historique AFTER INSERT OR UPDATE OF statut ON reservation
    FOR EACH ROW EXECUTE FUNCTION suivre_lecon();
