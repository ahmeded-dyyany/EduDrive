-- Périodes exactes facultatives. Une échéance seule ne donne pas la durée d'une immobilisation.
CREATE TABLE immobilisation (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vehicule_id bigint NOT NULL REFERENCES vehicule,
    debut timestamp NOT NULL, fin timestamp NOT NULL CHECK (fin > debut),
    motif text NOT NULL
);
CREATE INDEX immobilisation_periode ON immobilisation USING gist (vehicule_id,tsrange(debut,fin));
CREATE INDEX messages_recus ON message(destinataire_id,envoi DESC);
CREATE INDEX audit_auteur ON audit(auteur_id,instant DESC);
CREATE INDEX reservations_origine ON reservation(creneau_reserve);

CREATE VIEW activite_detail AS
    SELECT r.debut::date jour, r.moniteur_id, r.vehicule_id, t.categorie, r.statut,
           count(*) total, count(DISTINCT r.eleve_id) eleves,
           sum(r.duree_minutes) FILTER (WHERE r.statut <> 'ANNULEE') minutes_reservees,
           coalesce(sum(extract(epoch FROM r.fin_reelle-r.debut_reel)/60),0) minutes_reelles
    FROM reservation r JOIN creneau c ON c.id=r.creneau_id JOIN type_lecon t ON t.nom=c.type_lecon
    GROUP BY 1,2,3,4,5;

-- Compter une seule fois les plages alternatives qui se recouvrent.
CREATE FUNCTION occupation_ressources(du timestamp, au timestamp)
RETURNS TABLE(ressource text, identifiant bigint, offertes numeric, disponibles numeric,
              reservees numeric, utilisees numeric, occupation_pct numeric)
LANGUAGE sql STABLE AS $$
    WITH offres AS (
        SELECT x.genre,x.id,range_agg(tsrange(c.debut,c.debut+c.duree_minutes*interval '1 minute')
                                      * tsrange(du,au)) plages
        FROM creneau c CROSS JOIN LATERAL
            (VALUES ('VEHICULE',c.vehicule_id),('MONITEUR',c.moniteur_id)) x(genre,id)
        WHERE c.valide AND c.debut < au AND c.debut+c.duree_minutes*interval '1 minute' > du
        GROUP BY 1,2
    ), retraits AS (
        SELECT 'VEHICULE' genre,vehicule_id id,range_agg(tsrange(debut,fin)) plages
        FROM immobilisation WHERE debut < au AND fin > du GROUP BY 2
        UNION ALL
        SELECT 'MONITEUR',moniteur_id,range_agg(tsrange(debut,fin))
        FROM disponibilite WHERE statut='VALIDEE' AND nature <> 'TRAVAIL' AND debut < au AND fin > du GROUP BY 2
    ), lecons AS (
        SELECT x.genre,x.id,range_agg(r.plage * tsrange(du,au)) prevues,
               range_agg(tsrange(debut_reel,fin_reelle) * tsrange(du,au))
                   FILTER (WHERE r.statut='TERMINEE') effectuees
        FROM reservation r CROSS JOIN LATERAL
             (VALUES ('VEHICULE',r.vehicule_id),('MONITEUR',r.moniteur_id)) x(genre,id)
        WHERE r.statut <> 'ANNULEE' AND (r.plage && tsrange(du,au)
           OR (r.statut='TERMINEE' AND tsrange(debut_reel,fin_reelle) && tsrange(du,au)))
        GROUP BY 1,2
    ), plages AS (
        SELECT genre,id,coalesce(o.plages,'{}') - coalesce(t.plages,'{}') capacite,
               coalesce(l.prevues,'{}') occupe,coalesce(l.effectuees,'{}') reel
        FROM offres o FULL JOIN lecons l USING(genre,id) LEFT JOIN retraits t USING(genre,id)
    ), minutes AS (
        SELECT genre,id,
        (SELECT coalesce(sum(extract(epoch FROM upper(p)-lower(p))/60),0) FROM unnest(capacite) p) offre,
        (SELECT coalesce(sum(extract(epoch FROM upper(p)-lower(p))/60),0) FROM unnest(capacite-occupe) p) libre,
        (SELECT coalesce(sum(extract(epoch FROM upper(p)-lower(p))/60),0) FROM unnest(occupe) p) reserve,
        (SELECT coalesce(sum(extract(epoch FROM upper(p)-lower(p))/60),0) FROM unnest(reel) p) utilise
        FROM plages
    )
    SELECT genre,id,offre,libre,reserve,utilise,round((offre-libre)*100/nullif(offre,0),2) FROM minutes
$$;

CREATE VIEW demande_horaire AS
    SELECT c.debut::date jour, extract(hour FROM c.debut)::int heure, t.categorie,
           count(*) intentions_confirmees
    FROM reservation r JOIN creneau c ON c.id=r.creneau_reserve
    JOIN type_lecon t ON t.nom=c.type_lecon GROUP BY 1,2,3;

CREATE VIEW progression_moniteur AS
    SELECT r.debut::date jour,r.moniteur_id,e.competence,count(*) evaluations,
           sum(e.niveau) points, count(*) FILTER (WHERE e.niveau < 3) a_consolider
    FROM evaluation e JOIN reservation r ON r.id=e.lecon_id GROUP BY 1,2,3;

-- Les créneaux immobilisés disparaissent aussi des lectures de disponibilité.
CREATE OR REPLACE VIEW offre AS
    SELECT c.id,c.debut,c.duree_minutes,c.type_lecon,c.moniteur_id,c.vehicule_id,c.lieu,
        c.valide AND u.actif AND NOT EXISTS (
            SELECT FROM disponibilite d WHERE d.moniteur_id=c.moniteur_id AND d.statut='VALIDEE'
            AND d.nature <> 'TRAVAIL' AND c.debut < d.fin
            AND d.debut < c.debut + c.duree_minutes * interval '1 minute'
        ) AND NOT EXISTS (
            SELECT FROM immobilisation i WHERE i.vehicule_id=c.vehicule_id
            AND tsrange(i.debut,i.fin) && tsrange(c.debut,c.debut+c.duree_minutes*interval '1 minute')
        ) AS valide
    FROM creneau c JOIN utilisateur u ON u.id=c.moniteur_id;
