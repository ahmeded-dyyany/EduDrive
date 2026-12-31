-- Une indisponibilité datée s'applique aux deux ressources du créneau.
-- L'état courant de la flotte ne permet pas de déduire son état passé.
CREATE OR REPLACE FUNCTION occupation_ressources(du timestamp, au timestamp)
RETURNS TABLE(ressource text, identifiant bigint, offertes numeric, disponibles numeric,
              reservees numeric, utilisees numeric, occupation_pct numeric)
LANGUAGE sql STABLE AS $$
    WITH cibles AS (
        SELECT c.moniteur_id, c.vehicule_id, f.disponible,
               tsrange(c.debut,c.debut+c.duree_minutes*interval '1 minute') * tsrange(du,au) AS plage
        FROM creneau c JOIN flotte f ON f.id=c.vehicule_id
        WHERE c.valide AND c.debut < au AND c.debut+c.duree_minutes*interval '1 minute' > du
    ), capacites AS (
        SELECT c.moniteur_id,c.vehicule_id,
            tsmultirange(CASE WHEN c.disponible THEN c.plage
                ELSE c.plage * tsrange(NULL,localtimestamp) END)
            - coalesce((SELECT range_agg(tsrange(i.debut,i.fin)) FROM immobilisation i
                        WHERE i.vehicule_id=c.vehicule_id AND tsrange(i.debut,i.fin) && c.plage),'{}')
            - coalesce((SELECT range_agg(tsrange(d.debut,d.fin)) FROM disponibilite d
                        WHERE d.moniteur_id=c.moniteur_id AND d.statut='VALIDEE' AND d.nature <> 'TRAVAIL'
                          AND tsrange(d.debut,d.fin) && c.plage),'{}') AS plages
        FROM cibles c
    ), offres AS (
        SELECT x.genre,x.id,range_agg(c.plages) AS plages
        FROM capacites c CROSS JOIN LATERAL
            (VALUES ('VEHICULE',c.vehicule_id),('MONITEUR',c.moniteur_id)) x(genre,id)
        GROUP BY 1,2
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
        SELECT genre,id,coalesce(o.plages,'{}') capacite,
               coalesce(l.prevues,'{}') occupe,coalesce(l.effectuees,'{}') reel
        FROM offres o FULL JOIN lecons l USING(genre,id)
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
