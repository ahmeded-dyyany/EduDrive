-- Audit minimal. Ne jamais recopier hachages, jetons, messages ou coordonnées GPS.
CREATE FUNCTION tracer_changement() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    ancien jsonb;
    nouveau jsonb;
BEGIN
    IF TG_TABLE_NAME='utilisateur' THEN
        ancien := jsonb_build_object('actif',OLD.actif,'role',OLD.role);
        nouveau := jsonb_build_object('actif',NEW.actif,'role',NEW.role);
    ELSE
        ancien := jsonb_build_object('statut',OLD.statut,'creneau',OLD.creneau_id);
        nouveau := jsonb_build_object('statut',NEW.statut,'creneau',NEW.creneau_id);
    END IF;
    IF ancien IS DISTINCT FROM nouveau THEN
        INSERT INTO audit(action,cible,avant,apres) VALUES ('MODIFICATION_'||upper(TG_TABLE_NAME),NEW.id,ancien,nouveau);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER journal_compte AFTER UPDATE OF actif,role ON utilisateur
    FOR EACH ROW EXECUTE FUNCTION tracer_changement();
CREATE TRIGGER journal_lecon AFTER UPDATE OF statut,creneau_id ON reservation
    FOR EACH ROW EXECUTE FUNCTION tracer_changement();

-- Empêcher la disparition d'une autorisation utilisée ou d'un crédit qui laisserait
-- une dette injustifiée. Une correction par mouvement reste possible.
CREATE FUNCTION dette_couverte() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    titulaire bigint;
    dette bigint;
BEGIN
    titulaire := CASE WHEN TG_OP='DELETE' THEN OLD.eleve_id ELSE NEW.eleve_id END;
    SELECT -solde::bigint INTO dette FROM forfait WHERE eleve_id=titulaire FOR UPDATE;
    IF dette > 0 AND NOT EXISTS (
        SELECT FROM reservation r JOIN derogation d USING(eleve_id,operation_id)
        WHERE r.eleve_id=titulaire AND d.creneau_id=r.creneau_reserve AND d.manque_minutes>=dette
    ) THEN
        RAISE EXCEPTION 'Dette sans couverture' USING ERRCODE='23514';
    END IF;
    RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER dette_forfait AFTER INSERT OR UPDATE ON forfait
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION dette_couverte();
CREATE CONSTRAINT TRIGGER dette_decision AFTER DELETE ON derogation
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION dette_couverte();
CREATE CONSTRAINT TRIGGER dette_lecon AFTER DELETE ON reservation
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION dette_couverte();

CREATE FUNCTION decision_figee() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT FROM reservation WHERE eleve_id=OLD.eleve_id AND operation_id=OLD.operation_id) THEN
        RAISE EXCEPTION 'Dérogation utilisée' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER conserver_decision BEFORE UPDATE OR DELETE ON derogation
    FOR EACH ROW EXECUTE FUNCTION decision_figee();

-- Ne pas inventer la date d'inscription des élèves historiques.
ALTER TABLE eleve ADD COLUMN inscrit_le date;
ALTER TABLE eleve ALTER COLUMN inscrit_le SET DEFAULT CURRENT_DATE;
