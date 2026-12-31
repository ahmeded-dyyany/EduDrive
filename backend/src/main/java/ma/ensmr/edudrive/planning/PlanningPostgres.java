package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.persistence.Reservations;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
@Profile("postgres")
class PlanningPostgres extends PlanningJdbc {
    private final Reservations reservations;

    PlanningPostgres(JdbcClient jdbc, Reservations reservations) {
        super(jdbc);
        this.reservations = reservations;
    }

    @Override
    protected String table(String nom) {
        return switch (nom) {
            case "lecon" -> "reservation";
            case "vehicule" -> "flotte";
            case "creneau" -> "offre";
            default -> nom;
        };
    }

    @Override
    protected String disponibilite() { return "(v.disponible AND c.valide)"; }

    // Les opérations multi-créneaux (report, arbitrage...) sont exclusives.
    public void verrouiller() {
        jdbc.sql("SELECT pg_advisory_xact_lock(31001)").query().listOfRows();
    }

    public void verrouillerReservation(long eleve, long creneau) {
        jdbc.sql("SELECT pg_advisory_xact_lock_shared(31001)").query().listOfRows();
        jdbc.sql("SELECT eleve_id FROM forfait WHERE eleve_id = ? FOR UPDATE").param(eleve).query(Long.class).list();
        jdbc.sql("SELECT id FROM creneau WHERE id = ? FOR SHARE").param(creneau).query(Long.class).list();
        jdbc.sql("SELECT id FROM moniteur WHERE id = (SELECT moniteur_id FROM creneau WHERE id = ?) FOR UPDATE")
                .param(creneau).query(Long.class).list();
        jdbc.sql("SELECT id FROM vehicule WHERE id = (SELECT vehicule_id FROM creneau WHERE id = ?) FOR UPDATE")
                .param(creneau).query(Long.class).list();
    }

    public List<Lecon> chevauchements(Creneau c, long eleve) {
        return sql(LECONS + """
                WHERE l.statut <> 'ANNULEE' AND l.plage && tsrange(?, ?, '[)')
                  AND (l.eleve_id = ? OR l.moniteur_id = ? OR l.vehicule_id = ?)
                """).params(c.debut(), c.fin(), eleve, c.moniteurId(), c.vehiculeId()).query(LECON).list();
    }

    public List<Creneau> offres(long eleve, LocalDateTime minimum, LocalDate date, Long moniteur,
                                String type, Integer duree) {
        return sql(CRENEAUX + """
                JOIN lieu site ON site.nom = c.lieu
                WHERE (site.capacite IS NULL OR pic_lieu(c.lieu, tsrange(c.debut,
                    c.debut + c.duree_minutes * interval '1 minute', '[)'), NULL) < site.capacite)
                  AND c.valide AND v.disponible AND c.debut >= :minimum
                  AND c.debut >= :debut AND c.debut < :fin
                  AND (:moniteur::bigint IS NULL OR c.moniteur_id = :moniteur)
                  AND (:type::text IS NULL OR lower(c.type_lecon) = lower(:type))
                  AND (:duree::integer IS NULL OR c.duree_minutes = :duree)
                  AND NOT EXISTS (
                      SELECT FROM reservation r WHERE r.statut <> 'ANNULEE'
                        AND r.plage && tsrange(c.debut, c.debut + c.duree_minutes * interval '1 minute', '[)')
                        AND (r.eleve_id = :eleve OR r.moniteur_id = c.moniteur_id OR r.vehicule_id = c.vehicule_id))
                ORDER BY c.debut, c.id
                """).param("minimum", minimum).param("debut", debut(date)).param("fin", fin(date))
                .param("moniteur", moniteur).param("type", type).param("duree", duree)
                .param("eleve", eleve).query(CRENEAU).list();
    }

    private LocalDateTime debut(LocalDate date) {
        return (date == null ? LocalDate.of(1, 1, 1) : date).atStartOfDay();
    }

    private LocalDateTime fin(LocalDate date) {
        return (date == null ? LocalDate.of(10000, 1, 1) : date.plusDays(1)).atStartOfDay();
    }

    public List<Lecon> agenda(Long eleve, Long moniteur, Long vehicule, LocalDate date) {
        return reservations.agenda(eleve, moniteur, vehicule, debut(date), fin(date));
    }

    public Map<Statut, Long> totaux(LocalDate debut, LocalDate fin) {
        return reservations.totaux(debut(debut), fin(fin)).stream()
                .collect(Collectors.toMap(Reservations.Total::statut, Reservations.Total::nombre));
    }

    public void attribuer(Forfait f, long modeleId) {
        jdbc.sql("""
                INSERT INTO forfait (eleve_id, solde, fin_validite, minutes_initiales, examens_blancs, modele_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(f.eleveId(), f.soldeMinutes(), f.finValidite(), f.minutesInitiales(),
                        f.examensBlancs(), modeleId).update();
    }

    public List<Forfait> soldes(boolean epuises, LocalDate echeance) {
        return jdbc.sql("""
                SELECT eleve_id, solde AS solde_minutes, fin_validite, minutes_initiales, examens_blancs
                FROM forfait WHERE (NOT ? OR solde <= 0) AND fin_validite <= ? ORDER BY eleve_id
                """).params(epuises, echeance == null ? LocalDate.of(9999, 12, 31) : echeance)
                .query(Forfait.class).list();
    }

    public void evaluer(Evaluation e) {
        if (jdbc.sql("SELECT nom FROM competence WHERE nom = ?").param(e.competence()).query(String.class).optional().isEmpty()) {
            throw ErreurApi.refus("COMPETENCE_INCONNUE", "Choisissez une compétence du référentiel.", "competence");
        }
        super.evaluer(e);
    }
}
