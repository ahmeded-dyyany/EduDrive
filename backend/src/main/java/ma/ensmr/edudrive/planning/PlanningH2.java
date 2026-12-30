package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("p1")
class PlanningH2 implements Planning {
    private static final String CRENEAUX = """
            SELECT c.*, v.disponible FROM p1_creneau c
            JOIN p1_vehicule v ON v.id = c.vehicule_id
            """;
    private static final String LECONS = """
            SELECT l.id AS lecon_id, l.eleve_id, l.operation_id, l.creneau_reserve,
                   l.statut, l.debut_reel, l.fin_reelle, c.*, v.disponible
            FROM p1_lecon l JOIN p1_creneau c ON l.creneau_id = c.id
            JOIN p1_vehicule v ON v.id = c.vehicule_id
            """;
    private static final RowMapper<Creneau> CRENEAU = (rs, i) -> new Creneau(
            rs.getLong("id"), rs.getObject("debut", LocalDateTime.class),
            rs.getInt("duree_minutes"), rs.getString("type_lecon"),
            rs.getLong("moniteur_id"), rs.getLong("vehicule_id"),
            rs.getString("lieu"), rs.getBoolean("disponible"));
    private static final RowMapper<Lecon> LECON = (rs, i) -> new Lecon(
            rs.getLong("lecon_id"), rs.getLong("eleve_id"), CRENEAU.mapRow(rs, i),
            rs.getLong("creneau_reserve"), rs.getString("operation_id"),
            Statut.valueOf(rs.getString("statut")), rs.getObject("debut_reel", LocalDateTime.class),
            rs.getObject("fin_reelle", LocalDateTime.class));
    private final JdbcClient jdbc;

    PlanningH2(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void verrouiller() {
        // La transaction garde cette ligne jusqu'au commit ou au rollback.
        jdbc.sql("SELECT id FROM p1_verrou WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }

    public List<Creneau> creneaux() {
        return jdbc.sql(CRENEAUX + " ORDER BY c.debut, c.id").query(CRENEAU).list();
    }

    public Optional<Creneau> creneau(long id) {
        return jdbc.sql(CRENEAUX + " WHERE c.id = ?").param(id).query(CRENEAU).optional();
    }

    public List<Lecon> lecons() {
        return jdbc.sql(LECONS + " ORDER BY c.debut, l.id").query(LECON).list();
    }

    public Optional<Lecon> lecon(long id) {
        return jdbc.sql(LECONS + " WHERE l.id = ?").param(id).query(LECON).optional();
    }

    public Optional<Lecon> parOperation(long eleveId, String operationId) {
        return jdbc.sql(LECONS + " WHERE l.eleve_id = ? AND l.operation_id = ?")
                .params(eleveId, operationId).query(LECON).optional();
    }

    public List<Forfait> forfaits() {
        return jdbc.sql("SELECT *, solde AS solde_minutes FROM p1_forfait ORDER BY eleve_id")
                .query(Forfait.class).list();
    }

    public Optional<Forfait> forfait(long eleveId) {
        return jdbc.sql("SELECT *, solde AS solde_minutes FROM p1_forfait WHERE eleve_id = ?")
                .param(eleveId).query(Forfait.class).optional();
    }

    public List<Modele> modeles() {
        return jdbc.sql("SELECT * FROM p1_modele ORDER BY id").query(Modele.class).list();
    }

    public void attribuer(Forfait f) {
        jdbc.sql("INSERT INTO p1_forfait VALUES (?, ?, ?, ?, ?)")
                .params(f.eleveId(), f.soldeMinutes(), f.finValidite(), f.minutesInitiales(), f.examensBlancs()).update();
    }

    public void prolonger(long eleveId, java.time.LocalDate fin) {
        jdbc.sql("UPDATE p1_forfait SET fin_validite = ? WHERE eleve_id = ?").params(fin, eleveId).update();
    }

    public void ajuster(long eleveId, int minutes, String nature, long auteur, String motif) {
        jdbc.sql("INSERT INTO p1_mouvement (eleve_id, nature, minutes, auteur_id, motif) VALUES (?, ?, ?, ?, ?)")
                .params(eleveId, nature, minutes, auteur, motif).update();
        if (minutes != 0) modifierSolde(eleveId, minutes);
    }

    public void autoriser(Derogation d) {
        jdbc.sql("""
                INSERT INTO p1_derogation (eleve_id, operation_id, creneau_id, manque_minutes, secretaire_id, motif)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(d.eleveId(), d.operationId(), d.creneauId(), d.manqueMinutes(), d.secretaireId(), d.motif()).update();
    }

    public Optional<Derogation> derogation(long eleveId, String operationId) {
        return jdbc.sql("SELECT * FROM p1_derogation WHERE eleve_id=? AND operation_id=?")
                .params(eleveId, operationId).query(Derogation.class).optional();
    }

    public List<Vehicule> vehiculesDisponibles() {
        return jdbc.sql("SELECT id, immatriculation FROM p1_vehicule WHERE disponible ORDER BY id")
                .query(Vehicule.class).list();
    }

    public long confirmer(long eleveId, long creneauId, String operationId) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO p1_lecon (eleve_id, creneau_id, creneau_reserve, operation_id, statut)
                VALUES (?, ?, ?, ?, 'CONFIRMEE')
                """).params(eleveId, creneauId, creneauId, operationId).update(cle, "id");
        return cle.getKey().longValue();
    }

    public void mouvement(long eleveId, long leconId, String nature, int minutes) {
        jdbc.sql("INSERT INTO p1_mouvement (eleve_id, lecon_id, nature, minutes) VALUES (?, ?, ?, ?)")
                .params(eleveId, leconId, nature, minutes).update();
        modifierSolde(eleveId, minutes);
    }

    private void modifierSolde(long eleveId, int minutes) {
        jdbc.sql("UPDATE p1_forfait SET solde = solde + ? WHERE eleve_id = ?")
                .params(minutes, eleveId).update();
    }

    public List<Mouvement> mouvements(long eleveId) {
        return jdbc.sql("""
                SELECT lecon_id, nature, minutes, date_mouvement, auteur_id, motif
                FROM p1_mouvement WHERE eleve_id = ? ORDER BY id DESC
                """).param(eleveId).query(Mouvement.class).list();
    }

    public void reporter(long leconId, long creneauId) {
        jdbc.sql("UPDATE p1_lecon SET creneau_id = ? WHERE id = ?").params(creneauId, leconId).update();
    }

    public long demander(long leconId, long auteurId, long initialId, long cibleId, String motif) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO p1_modification (lecon_id, auteur_id, initial_id, cible_id, motif, statut)
                VALUES (?, ?, ?, ?, ?, 'EN_ATTENTE')
                """).params(leconId, auteurId, initialId, cibleId, motif).update(cle, "id");
        return cle.getKey().longValue();
    }

    public List<Modification> modifications() {
        return jdbc.sql("SELECT * FROM p1_modification ORDER BY id DESC").query(Modification.class).list();
    }

    public Optional<Modification> modification(long id) {
        return jdbc.sql("SELECT * FROM p1_modification WHERE id = ?").param(id).query(Modification.class).optional();
    }

    public void decider(long id, Decision statut, long cibleId, String reponse, Long decideurId) {
        jdbc.sql("UPDATE p1_modification SET statut=?, cible_id=?, reponse=?, decideur_id=? WHERE id=?")
                .param(statut.name()).param(cibleId).param(reponse).param(decideurId).param(id).update();
    }

    public void notifier(long destinataireId, long leconId, String message) {
        jdbc.sql("INSERT INTO p1_notification (destinataire_id, lecon_id, message) VALUES (?, ?, ?)")
                .params(destinataireId, leconId, message).update();
    }

    public List<Notification> notifications(long destinataireId) {
        return jdbc.sql("""
                SELECT id, lecon_id, message, date_envoi FROM p1_notification
                WHERE destinataire_id = ? ORDER BY id DESC
                """).param(destinataireId).query(Notification.class).list();
    }

    public void changerStatut(long id, Statut statut, LocalDateTime debutReel, LocalDateTime finReelle) {
        jdbc.sql("UPDATE p1_lecon SET statut = ?, debut_reel = ?, fin_reelle = ? WHERE id = ?")
                .param(statut.name()).param(debutReel).param(finReelle).param(id).update();
    }

    public void evaluer(Evaluation e) {
        try {
            jdbc.sql("INSERT INTO p1_evaluation (lecon_id, competence, niveau, commentaire) VALUES (?, ?, ?, ?)")
                    .param(e.leconId()).param(e.competence()).param(e.niveau()).param(e.commentaire()).update();
        } catch (DuplicateKeyException ex) {
            throw ErreurApi.conflit("DEJA_EVALUEE", "Cette compétence a déjà été évaluée.", "competence");
        }
    }

    public List<Evaluation> evaluations(long eleveId) {
        return jdbc.sql("""
                SELECT e.lecon_id, e.competence, e.niveau, e.commentaire
                FROM p1_evaluation e JOIN p1_lecon l ON l.id = e.lecon_id
                WHERE l.eleve_id = ? ORDER BY l.id, e.competence
                """).param(eleveId).query(Evaluation.class).list();
    }
}
