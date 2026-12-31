-- Vérification différée car P1 écrit la réservation, le mouvement puis le solde.
CREATE FUNCTION verifier_comptabilite() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    titulaire bigint;
    seance bigint;
    initial integer;
    courant integer;
BEGIN
    titulaire := CASE WHEN TG_OP='DELETE' THEN OLD.eleve_id ELSE NEW.eleve_id END;
    SELECT minutes_initiales, solde INTO initial, courant
        FROM forfait WHERE eleve_id=titulaire FOR UPDATE;
    IF FOUND AND courant <> initial + coalesce((SELECT sum(minutes) FROM mouvement WHERE eleve_id=titulaire),0) THEN
        RAISE EXCEPTION 'Solde incohérent pour le forfait %', titulaire USING ERRCODE='23514';
    END IF;
    IF TG_TABLE_NAME='reservation' THEN
        seance := NEW.id;
    ELSIF TG_TABLE_NAME='mouvement' THEN
        seance := CASE WHEN TG_OP='DELETE' THEN OLD.lecon_id ELSE NEW.lecon_id END;
    END IF;
    IF EXISTS (
        SELECT FROM reservation r JOIN creneau c ON c.id=r.creneau_reserve
        LEFT JOIN mouvement m ON m.lecon_id=r.id
        WHERE r.id=seance
        GROUP BY r.id,c.duree_minutes
        HAVING count(*) FILTER (WHERE m.nature='DEBIT' AND m.minutes=-c.duree_minutes) <> 1
           OR sum(m.minutes) FILTER (WHERE m.nature NOT LIKE 'REMBOURSEMENT%') <> -r.duree_minutes
           OR bool_or(m.nature LIKE 'REMBOURSEMENT%' AND
                       (r.statut <> 'ANNULEE' OR m.minutes <> r.duree_minutes))
    ) THEN
        RAISE EXCEPTION 'Mouvements incohérents pour la leçon %', seance USING ERRCODE='23514';
    END IF;
    RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER bilan_forfait AFTER INSERT OR UPDATE ON forfait
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verifier_comptabilite();
CREATE CONSTRAINT TRIGGER bilan_mouvement AFTER INSERT OR UPDATE OR DELETE ON mouvement
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verifier_comptabilite();
CREATE CONSTRAINT TRIGGER bilan_reservation AFTER INSERT OR UPDATE ON reservation
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verifier_comptabilite();

CREATE FUNCTION proteger_ecriture() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE reste bigint;
BEGIN
    IF TG_OP='UPDATE' THEN
        RAISE EXCEPTION 'Corriger par mouvement compensatoire' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN
        PERFORM 1 FROM forfait WHERE eleve_id=OLD.eleve_id FOR UPDATE;
        RETURN OLD;
    END IF;
    PERFORM 1 FROM forfait WHERE eleve_id=NEW.eleve_id FOR UPDATE;
    SELECT f.minutes_initiales + coalesce(sum(m.minutes),0) + NEW.minutes INTO reste
        FROM forfait f LEFT JOIN mouvement m ON m.eleve_id=f.eleve_id
        WHERE f.eleve_id=NEW.eleve_id GROUP BY f.eleve_id;
    IF NEW.minutes < 0 AND reste < 0 AND NOT (
        NEW.nature='DEBIT' AND EXISTS (
            SELECT FROM reservation r JOIN derogation d USING(eleve_id,operation_id)
            JOIN utilisateur u ON u.id=d.secretaire_id
            WHERE r.id=NEW.lecon_id AND d.creneau_id=r.creneau_reserve
              AND d.manque_minutes >= -reste AND u.role='SECRETAIRE'
        )
    ) THEN
        RAISE EXCEPTION 'Dépassement sans dérogation suffisante' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER controle_ecriture BEFORE INSERT OR UPDATE OR DELETE ON mouvement
    FOR EACH ROW EXECUTE FUNCTION proteger_ecriture();

CREATE FUNCTION proteger_forfait() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.eleve_id, NEW.minutes_initiales) IS DISTINCT FROM (OLD.eleve_id, OLD.minutes_initiales) THEN
        RAISE EXCEPTION 'Titulaire et crédit initial immuables' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER origine_forfait BEFORE UPDATE ON forfait FOR EACH ROW EXECUTE FUNCTION proteger_forfait();

-- Un changement de la durée d'origine fausserait les débits après report.
CREATE FUNCTION proteger_origine() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT FROM reservation WHERE creneau_reserve=OLD.id) THEN
        RAISE EXCEPTION 'Créneau initial déjà utilisé' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER origine_lecon BEFORE UPDATE OF duree_minutes,moniteur_id,vehicule_id,debut,lieu ON creneau
    FOR EACH ROW EXECUTE FUNCTION proteger_origine();

-- Le pic exact est atteint au début de la fenêtre ou d'une autre séance.
CREATE INDEX creneaux_lieu ON creneau(lieu,id);
CREATE INDEX reservations_creneau ON reservation(creneau_id) WHERE statut <> 'ANNULEE';
CREATE FUNCTION pic_lieu(site text, fenetre tsrange, ignorer bigint) RETURNS bigint
LANGUAGE sql STABLE AS $$
    WITH evenements AS (
        SELECT greatest(lower(r.plage),lower(fenetre)) AS t, 1 AS variation
        FROM reservation r JOIN creneau c ON r.creneau_id=c.id
        WHERE c.lieu=site AND r.statut <> 'ANNULEE' AND r.plage && fenetre AND r.id IS DISTINCT FROM ignorer
        UNION ALL
        SELECT upper(r.plage), -1
        FROM reservation r JOIN creneau c ON r.creneau_id=c.id
        WHERE c.lieu=site AND r.statut <> 'ANNULEE' AND r.plage && fenetre AND r.id IS DISTINCT FROM ignorer
    )
    SELECT coalesce(max(n),0) FROM (SELECT sum(variation) OVER (ORDER BY t) n FROM evenements) pics
$$;

CREATE FUNCTION verifier_lieu() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE site text; places integer;
BEGIN
    IF NEW.statut='ANNULEE' THEN RETURN NEW; END IF;
    SELECT l.nom,l.capacite INTO site,places FROM creneau c JOIN lieu l ON l.nom=c.lieu
        WHERE c.id=NEW.creneau_id FOR NO KEY UPDATE OF l;
    IF places IS NOT NULL AND pic_lieu(site,NEW.plage,NEW.id) >= places THEN
        RAISE EXCEPTION 'Capacité du lieu atteinte' USING ERRCODE='23P01', CONSTRAINT='capacite_lieu';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER occupation AFTER INSERT OR UPDATE OF creneau_id,statut ON reservation
    FOR EACH ROW EXECUTE FUNCTION verifier_lieu();

CREATE FUNCTION verifier_reduction() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.capacite IS NOT NULL AND pic_lieu(NEW.nom,tsrange(NULL,NULL),NULL) > NEW.capacite THEN
        RAISE EXCEPTION 'Capacité inférieure au pic existant' USING ERRCODE='23P01';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER reduction BEFORE UPDATE OF capacite ON lieu FOR EACH ROW EXECUTE FUNCTION verifier_reduction();
