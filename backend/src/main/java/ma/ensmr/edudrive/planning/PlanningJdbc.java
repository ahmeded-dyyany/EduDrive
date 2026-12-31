package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// SQL commun aux deux moteurs. Le préfixe logique isole les noms de tables du prototype.
abstract class PlanningJdbc implements Planning {
    protected static final String CRENEAUX = """
            SELECT c.*, {disponibilite} AS disponible FROM edu_creneau c
            JOIN edu_vehicule v ON v.id = c.vehicule_id
            """;
    protected static final String LECONS = """
            SELECT l.id AS lecon_id, l.eleve_id, l.operation_id, l.creneau_reserve,
                   l.statut, l.debut_reel, l.fin_reelle, c.*, {disponibilite} AS disponible
            FROM edu_lecon l JOIN edu_creneau c ON l.creneau_id = c.id
            JOIN edu_vehicule v ON v.id = c.vehicule_id
            """;
    protected static final RowMapper<Creneau> CRENEAU = (rs, i) -> new Creneau(
            rs.getLong("id"), rs.getObject("debut", LocalDateTime.class),
            rs.getInt("duree_minutes"), rs.getString("type_lecon"),
            rs.getLong("moniteur_id"), rs.getLong("vehicule_id"),
            rs.getString("lieu"), rs.getBoolean("disponible"));
    protected static final RowMapper<Lecon> LECON = (rs, i) -> new Lecon(
            rs.getLong("lecon_id"), rs.getLong("eleve_id"), CRENEAU.mapRow(rs, i),
            rs.getLong("creneau_reserve"), rs.getString("operation_id"),
            Statut.valueOf(rs.getString("statut")), rs.getObject("debut_reel", LocalDateTime.class),
            rs.getObject("fin_reelle", LocalDateTime.class));
    private final ForfaitsJdbc gestionForfaits = new ForfaitsJdbc(this::sql);
    private final DemandesJdbc demandes = new DemandesJdbc(this::sql);
    protected final JdbcClient jdbc;

    PlanningJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    protected abstract String table(String nom);
    protected abstract String disponibilite();

    private static final java.util.regex.Pattern TABLE =
            java.util.regex.Pattern.compile("\\bedu_([a-z]+)\\b");

    private String requete(String texte) {
        // Le dialecte ne résout que les identifiants logiques des requêtes constantes.
        return TABLE.matcher(texte).replaceAll(m -> table(m.group(1)))
                .replace("{disponibilite}", disponibilite());
    }

    protected JdbcClient.StatementSpec sql(String texte) {
        return jdbc.sql(requete(texte));
    }

    public List<Creneau> creneaux() {
        return sql(CRENEAUX + " ORDER BY c.debut, c.id").query(CRENEAU).list();
    }

    public Optional<Creneau> creneau(long id) {
        return sql(CRENEAUX + " WHERE c.id = ?").param(id).query(CRENEAU).optional();
    }

    public List<Lecon> lecons() {
        return sql(LECONS + " ORDER BY c.debut, l.id").query(LECON).list();
    }

    public Optional<Lecon> lecon(long id) {
        return sql(LECONS + " WHERE l.id = ?").param(id).query(LECON).optional();
    }

    public Optional<Lecon> parOperation(long eleveId, String operationId) {
        return sql(LECONS + " WHERE l.eleve_id = ? AND l.operation_id = ?")
                .params(eleveId, operationId).query(LECON).optional();
    }

    public List<Forfait> forfaits() {
        return sql("SELECT *, solde AS solde_minutes FROM edu_forfait ORDER BY eleve_id")
                .query(Forfait.class).list();
    }

    public Optional<Forfait> forfait(long eleveId) {
        return sql("SELECT *, solde AS solde_minutes FROM edu_forfait WHERE eleve_id = ?")
                .param(eleveId).query(Forfait.class).optional();
    }

    public List<Modele> modeles() {
        return gestionForfaits.modeles();
    }

    public void attribuer(Forfait f) {
        gestionForfaits.attribuer(f);
    }

    public void prolonger(long eleveId, java.time.LocalDate fin) {
        gestionForfaits.prolonger(eleveId, fin);
    }

    public void ajuster(long eleveId, int minutes, String nature, long auteur, String motif) {
        gestionForfaits.ajuster(eleveId, minutes, nature, auteur, motif);
    }

    public void autoriser(Derogation d) {
        gestionForfaits.autoriser(d);
    }

    public Optional<Derogation> derogation(long eleveId, String operationId) {
        return gestionForfaits.derogation(eleveId, operationId);
    }

    public List<Vehicule> vehiculesDisponibles() {
        return sql("SELECT id, immatriculation FROM edu_vehicule WHERE disponible ORDER BY id")
                .query(Vehicule.class).list();
    }

    public long confirmer(long eleveId, long creneauId, String operationId) {
        var cle = new GeneratedKeyHolder();
        sql("""
                INSERT INTO edu_lecon (eleve_id, creneau_id, creneau_reserve, operation_id, statut)
                VALUES (?, ?, ?, ?, 'CONFIRMEE')
                """).params(eleveId, creneauId, creneauId, operationId).update(cle, "id");
        return cle.getKey().longValue();
    }

    public void mouvement(long eleveId, long leconId, String nature, int minutes) {
        gestionForfaits.mouvement(eleveId, leconId, nature, minutes);
    }

    public List<Mouvement> mouvements(long eleveId) {
        return gestionForfaits.mouvements(eleveId);
    }

    public void reporter(long leconId, long creneauId) {
        sql("UPDATE edu_lecon SET creneau_id = ? WHERE id = ?").params(creneauId, leconId).update();
    }

    public long demander(long leconId, long auteurId, long initialId, long cibleId, String motif) {
        return demandes.demander(leconId, auteurId, initialId, cibleId, motif);
    }

    public List<Modification> modifications() {
        return demandes.modifications();
    }

    public Optional<Modification> modification(long id) {
        return demandes.modification(id);
    }

    public void decider(long id, Decision statut, long cibleId, String reponse, Long decideurId) {
        demandes.decider(id, statut, cibleId, reponse, decideurId);
    }

    public void notifier(long destinataireId, long leconId, String message) {
        demandes.notifier(destinataireId, leconId, message);
    }

    public List<Notification> notifications(long destinataireId) {
        return demandes.notifications(destinataireId);
    }

    public void changerStatut(long id, Statut statut, LocalDateTime debutReel, LocalDateTime finReelle) {
        sql("UPDATE edu_lecon SET statut = ?, debut_reel = ?, fin_reelle = ? WHERE id = ?")
                .param(statut.name()).param(debutReel).param(finReelle).param(id).update();
    }

    public void evaluer(Evaluation e) {
        try {
            sql("INSERT INTO edu_evaluation (lecon_id, competence, niveau, commentaire) VALUES (?, ?, ?, ?)")
                    .param(e.leconId()).param(e.competence()).param(e.niveau()).param(e.commentaire()).update();
        } catch (DuplicateKeyException ex) {
            throw ErreurApi.conflit("DEJA_EVALUEE", "Cette compétence a déjà été évaluée.", "competence");
        }
    }

    public List<Evaluation> evaluations(long eleveId) {
        return sql("""
                SELECT e.lecon_id, e.competence, e.niveau, e.commentaire
                FROM edu_evaluation e JOIN edu_lecon l ON l.id = e.lecon_id
                WHERE l.eleve_id = ? ORDER BY l.id, e.competence
                """).param(eleveId).query(Evaluation.class).list();
    }
}
