-- Les opérations internes sans requête HTTP conservent une IP et un auteur inconnus.
CREATE OR REPLACE FUNCTION tracer_changement() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    ancien jsonb;
    nouveau jsonb;
    auteur bigint := nullif(current_setting('edudrive.auteur', true),'')::bigint;
    adresse inet := nullif(current_setting('edudrive.ip', true),'')::inet;
BEGIN
    IF TG_TABLE_NAME='utilisateur' THEN
        ancien := jsonb_build_object('actif',OLD.actif,'role',OLD.role,'suspendu',OLD.suspendu);
        nouveau := jsonb_build_object('actif',NEW.actif,'role',NEW.role,'suspendu',NEW.suspendu);
    ELSE
        ancien := jsonb_build_object('statut',OLD.statut,'creneau',OLD.creneau_id);
        nouveau := jsonb_build_object('statut',NEW.statut,'creneau',NEW.creneau_id);
    END IF;
    IF ancien IS DISTINCT FROM nouveau THEN
        INSERT INTO audit(auteur_id,action,cible,ip,avant,apres)
        VALUES (auteur,'MODIFICATION_'||upper(TG_TABLE_NAME),NEW.id,adresse,ancien,nouveau);
    END IF;
    RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION tracer_mouvement() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    titulaire forfait%ROWTYPE;
    ancien jsonb;
    nouveau jsonb;
BEGIN
    -- ForfaitsJdbc insère le mouvement avant de modifier le solde.
    SELECT * INTO STRICT titulaire FROM forfait WHERE eleve_id=NEW.eleve_id;
    ancien := jsonb_build_object('eleveId',NEW.eleve_id,'soldeMinutes',titulaire.solde);
    nouveau := ancien || jsonb_build_object('soldeMinutes',titulaire.solde+NEW.minutes);
    IF NEW.nature='ATTRIBUTION' THEN
        ancien := NULL;
        nouveau := nouveau || jsonb_build_object('modeleId',titulaire.modele_id,'finValidite',titulaire.fin_validite);
    END IF;
    INSERT INTO audit(auteur_id,action,cible,motif,ip,avant,apres)
    VALUES (coalesce(NEW.auteur_id,nullif(current_setting('edudrive.auteur',true),'')::bigint),
            NEW.nature,NEW.id,NEW.motif,nullif(current_setting('edudrive.ip',true),'')::inet,ancien,nouveau);
    RETURN NEW;
END $$;

CREATE FUNCTION tracer_echeance_forfait() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO audit(auteur_id,action,cible,ip,avant,apres)
    VALUES (nullif(current_setting('edudrive.auteur',true),'')::bigint,'MODIFICATION_ECHEANCE',NEW.eleve_id,
            nullif(current_setting('edudrive.ip',true),'')::inet,
            jsonb_build_object('finValidite',OLD.fin_validite),jsonb_build_object('finValidite',NEW.fin_validite));
    RETURN NEW;
END $$;
CREATE TRIGGER journal_echeance AFTER UPDATE OF fin_validite ON forfait
    FOR EACH ROW WHEN (OLD.fin_validite IS DISTINCT FROM NEW.fin_validite)
    EXECUTE FUNCTION tracer_echeance_forfait();
