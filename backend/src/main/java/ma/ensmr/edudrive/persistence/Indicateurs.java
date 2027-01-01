package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Lectures P4. Toutes les périodes sont semi-ouvertes [du, au). */
@Repository
@Profile("postgres")
public class Indicateurs {
    private final JdbcClient jdbc;

    public Indicateurs(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Jour(long actifs, long participants, long lecons, long absences, BigDecimal tauxAbsence,
                       long minutesReservees, BigDecimal minutesReelles) {}
    public record Activite(LocalDate jour, long moniteurId, long vehiculeId, String categorie, String statut,
                           long total, long eleves, Long minutesReservees, BigDecimal minutesReelles) {}
    public record Ressource(String ressource, long identifiant, BigDecimal offertes, BigDecimal disponibles,
                            BigDecimal reservees, BigDecimal utilisees, BigDecimal occupationPct) {}
    public record Demande(LocalDate jour, int heure, String categorie, long intentionsConfirmees) {}
    public record Niveau(long moniteurId, String competence, long evaluations, BigDecimal moyenne, long aConsolider) {}
    public record Resultats(String nature, Long moniteurId, long resultats, BigDecimal reussitePct,
                            BigDecimal joursDepuisPremiereLecon, BigDecimal joursDepuisInscription) {}

    public Jour bilan(LocalDate du, LocalDate au) {
        return jdbc.sql("""
                SELECT (SELECT count(*) FROM eleve e JOIN utilisateur u ON u.id=e.id WHERE u.actif) actifs,
                       count(distinct eleve_id) FILTER (WHERE statut <> 'ANNULEE') participants,
                       count(*) lecons, count(*) FILTER (WHERE statut='ABSENT') absences,
                       round(100.0*count(*) FILTER (WHERE statut='ABSENT') /
                           nullif(count(*) FILTER (WHERE statut IN ('TERMINEE','ABSENT')),0),2) taux_absence,
                       coalesce(sum(duree_minutes) FILTER (WHERE statut <> 'ANNULEE'),0) minutes_reservees,
                       coalesce(sum(extract(epoch FROM fin_reelle-debut_reel)/60),0) minutes_reelles
                FROM reservation WHERE debut>=? AND debut<?
                """).params(du,au).query(Jour.class).single();
    }

    public List<Activite> activite(LocalDate du, LocalDate au, String categorie) {
        return jdbc.sql("""
                SELECT * FROM activite_detail WHERE jour>=:du AND jour<:au
                AND (cast(:categorie as text) IS NULL OR categorie=:categorie)
                ORDER BY jour,moniteur_id,vehicule_id,statut
                """).param("du",du).param("au",au).param("categorie",categorie).query(Activite.class).list();
    }

    public List<Ressource> occupation(LocalDateTime du, LocalDateTime au) {
        return jdbc.sql("SELECT * FROM occupation_ressources(?,?) ORDER BY 1,2")
                .params(du,au).query(Ressource.class).list();
    }

    public List<Demande> demandes(LocalDate du, LocalDate au) {
        return jdbc.sql("SELECT * FROM demande_horaire WHERE jour>=? AND jour<? ORDER BY 1,2,3")
                .params(du,au).query(Demande.class).list();
    }

    public List<Niveau> niveaux(LocalDate du, LocalDate au) {
        return jdbc.sql("""
                SELECT moniteur_id,competence,sum(evaluations)::bigint evaluations,
                       round(sum(points)/sum(evaluations),2) moyenne,sum(a_consolider)::bigint a_consolider
                FROM progression_moniteur WHERE jour>=? AND jour<? GROUP BY 1,2 ORDER BY moyenne
                """).params(du,au).query(Niveau.class).list();
    }

    public List<Resultats> examens(LocalDate du, LocalDate au) {
        return jdbc.sql("""
                SELECT e.nature,e.moniteur_id,count(*) resultats,round(avg(e.admis::int)*100,2) reussite_pct,
                       round(avg(e.debut::date-premiere.jour),2) jours_depuis_premiere_lecon,
                       round(avg(e.debut::date-el.inscrit_le),2) jours_depuis_inscription
                FROM (
                    SELECT nature,moniteur_id,eleve_id,debut,admis FROM examen
                    UNION ALL
                    SELECT 'OFFICIEL',u.referent_id,c.eleve_id,s.debut,c.resultat='ADMIS'
                    FROM candidat c JOIN session_examen s ON c.examen_id=s.id JOIN eleve u ON u.id=c.eleve_id
                    WHERE c.resultat IN ('ADMIS','AJOURNE')
                    UNION ALL
                    SELECT 'BLANC',r.moniteur_id,b.eleve_id,r.debut,b.reussi
                    FROM blanc b JOIN reservation r ON r.id=b.lecon_id
                ) e JOIN eleve el ON el.id=e.eleve_id LEFT JOIN LATERAL (
                    SELECT min(r.debut)::date jour FROM reservation r
                    WHERE r.eleve_id=e.eleve_id AND r.statut='TERMINEE' AND r.debut<=e.debut
                ) premiere ON true
                WHERE e.debut>=? AND e.debut<? AND e.admis IS NOT NULL GROUP BY 1,2 ORDER BY 1,2
                """).params(du,au).query(Resultats.class).list();
    }
}
