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
                   l.{revision} AS revision, l.statut, l.debut_reel, l.fin_reelle, c.*, {disponibilite} AS disponible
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
            rs.getObject("fin_reelle", LocalDateTime.class), rs.getLong("revision"));
    private final ForfaitsJdbc gestionForfaits = new ForfaitsJdbc(this::sql);
    private final DemandesJdbc demandes = new DemandesJdbc(this::sql);
    protected final JdbcClient jdbc;

    PlanningJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    protected abstract String table(String nom);
    protected abstract String disponibilite();

    private static final java.util.regex.Pattern TABLE =
            java.util.regex.Pattern.compile("\\bedu_([a-z_]+)\\b");

    protected String colonneRevision() { return "revision"; }

    private String requete(String texte) {
        // Le dialecte ne résout que les identifiants logiques des requêtes constantes.
        return TABLE.matcher(texte).replaceAll(m -> table(m.group(1)))
                .replace("{disponibilite}", disponibilite())
                .replace("{revision}", colonneRevision());
    }

    protected JdbcClient.StatementSpec sql(String texte) {
        return jdbc.sql(requete(texte));
    }

    public List<Competence> competences() {
        return sql("""
                SELECT c.domaine, d.intitule, c.nom FROM edu_competence c
                JOIN edu_domaine d ON d.code = c.domaine WHERE c.active ORDER BY c.domaine, c.nom
                """).query(Competence.class).list();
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

    public long revision(long lecon) {
        return sql("SELECT {revision} FROM edu_lecon WHERE id=?").param(lecon).query(Long.class).single();
    }

    public List<Attente> attente(long creneau) {
        return sql("SELECT * FROM edu_attente WHERE creneau_id=? ORDER BY id").param(creneau).query(Attente.class).list();
    }

    public void rejoindre(long eleve, long creneau) {
        sql("INSERT INTO edu_attente (eleve_id,creneau_id) VALUES (?,?)").params(eleve, creneau).update();
    }

    public void retirer(long eleve, long creneau) {
        sql("DELETE FROM edu_attente WHERE eleve_id=? AND creneau_id=?").params(eleve, creneau).update();
    }

    public boolean rappeler(long id, LocalDateTime debut, int heures) {
        return sql("""
                INSERT INTO edu_rappel (lecon_id,debut,heures) SELECT CAST(? AS BIGINT),CAST(? AS TIMESTAMP),CAST(? AS INTEGER) WHERE NOT EXISTS
                (SELECT 1 FROM edu_rappel WHERE lecon_id=? AND debut=? AND heures=?)
                """).params(id, debut, heures, id, debut, heures).update() == 1;
    }

    public Optional<String> annotation(long lecon, long moniteur) {
        return sql("SELECT texte FROM edu_note_privee WHERE lecon_id=? AND moniteur_id=?")
                .params(lecon,moniteur).query(String.class).optional();
    }

    public void alerter(long dest, String cle, String message) {
        if (sql("INSERT INTO edu_alerte (destinataire,cle) SELECT CAST(? AS BIGINT),CAST(? AS VARCHAR(120)) WHERE NOT EXISTS (SELECT 1 FROM edu_alerte WHERE destinataire=? AND cle=?)")
                .params(dest,cle,dest,cle).update() == 1) {
            sql("INSERT INTO edu_notification (destinataire_id,message) VALUES (?,?)").params(dest,message).update();
        }
    }

    public void retirerAlerte(long dest, String cle) {
        sql("DELETE FROM edu_alerte WHERE destinataire=? AND cle=?").params(dest,cle).update();
    }

    public void bilan(Blanc b) {
        sql("INSERT INTO edu_blanc VALUES (?,?,?,?,?)")
                .params(b.leconId(),b.eleveId(),b.fautes(),b.observations(),b.reussi()).update();
    }

    public List<Blanc> bilans(long eleve) {
        return sql("SELECT * FROM edu_blanc WHERE eleve_id=? ORDER BY lecon_id").param(eleve).query(Blanc.class).list();
    }

    public long planifier(LocalDateTime debut, String lieu, int capacite) {
        var cle = new GeneratedKeyHolder();
        sql("INSERT INTO edu_examen (debut,lieu,capacite) VALUES (?,?,?)").params(debut,lieu,capacite).update(cle,"id");
        return cle.getKey().longValue();
    }

    public List<Epreuve> examens() {
        return sql("SELECT * FROM edu_examen ORDER BY debut,id").query(Epreuve.class).list();
    }

    public List<Candidat> candidats() {
        return sql("SELECT * FROM edu_candidat ORDER BY examen_id,eleve_id").query(Candidat.class).list();
    }

    public void inscrire(long examen, long eleve) {
        sql("INSERT INTO edu_candidat VALUES (?,?,'INSCRIT')").params(examen,eleve).update();
    }

    public void verdict(long examen, long eleve, String resultat) {
        sql("UPDATE edu_candidat SET resultat=? WHERE examen_id=? AND eleve_id=?").params(resultat,examen,eleve).update();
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
        sql("UPDATE edu_lecon SET creneau_id = ?, {revision} = {revision} + 1 WHERE id = ?").params(creneauId, leconId).update();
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
        sql("UPDATE edu_lecon SET statut = ?, debut_reel = ?, fin_reelle = ?, {revision} = {revision} + 1 WHERE id = ?")
                .param(statut.name()).param(debutReel).param(finReelle).param(id).update();
    }

    public void evaluer(Evaluation e) {
        try {
            sql("INSERT INTO edu_evaluation (lecon_id, competence, niveau, commentaire) VALUES (?, ?, ?, ?)")
                    .param(e.leconId()).param(e.competence()).param(e.niveau()).param(e.commentaire()).update();
            sql("UPDATE edu_lecon SET {revision} = {revision} + 1 WHERE id = ?").param(e.leconId()).update();
        } catch (DuplicateKeyException ex) {
            throw ErreurApi.conflit("DEJA_EVALUEE", "Cette compétence a déjà été évaluée.", "competence");
        }
    }

    public List<Evaluation> evaluations(long eleveId) {
        return sql("""
                SELECT e.lecon_id, e.competence, e.niveau, e.commentaire
                FROM edu_evaluation e JOIN edu_lecon l ON l.id = e.lecon_id
                JOIN edu_creneau c ON c.id = l.creneau_id
                WHERE l.eleve_id = ? ORDER BY c.debut, l.id, e.competence
                """).param(eleveId).query(Evaluation.class).list();
    }
}
