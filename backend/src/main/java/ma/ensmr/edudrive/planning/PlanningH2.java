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
                   l.statut, l.debut_reel, l.fin_reelle, l.revision, c.*, v.disponible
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
            rs.getObject("fin_reelle", LocalDateTime.class), rs.getLong("revision"));
    private final JdbcClient jdbc;

    PlanningH2(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long revision(long lecon) {
        return jdbc.sql("SELECT revision FROM p1_lecon WHERE id=?").param(lecon).query(Long.class).single();
    }

    public Optional<Operation> operation(long moniteur, String operationId) {
        return jdbc.sql("SELECT lecon_id,revision,contenu FROM p1_synchro WHERE moniteur_id=? AND operation_id=?")
                .params(moniteur,operationId).query(Operation.class).optional();
    }

    public void memoriser(long moniteur, String operationId, Operation op) {
        jdbc.sql("INSERT INTO p1_synchro VALUES (?,?,?,?,?)")
                .params(moniteur,operationId,op.leconId(),op.revision(),op.contenu()).update();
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
        return jdbc.sql("SELECT id, immatriculation, categorie, boite, etat FROM p1_vehicule WHERE disponible ORDER BY id")
                .query(Vehicule.class).list();
    }

    public List<Vehicule> parc() {
        return jdbc.sql("SELECT id, immatriculation, categorie, boite, etat FROM p1_vehicule ORDER BY id")
                .query(Vehicule.class).list();
    }

    public void etatVehicule(long id, String etat) {
        jdbc.sql("UPDATE p1_vehicule SET etat=?, disponible=? WHERE id=?")
                .params(etat, etat.equals("DISPONIBLE"), id).update();
    }

    public long publier(Creneau c) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO p1_creneau (debut,duree_minutes,type_lecon,moniteur_id,vehicule_id,lieu) VALUES (?,?,?,?,?,?)")
                .params(c.debut(), c.dureeMinutes(), c.type(), c.moniteurId(), c.vehiculeId(), c.lieu()).update(cle, "id");
        return cle.getKey().longValue();
    }

    public List<Plage> plages() {
        return jdbc.sql("SELECT * FROM p1_plage ORDER BY debut,id").query(Plage.class).list();
    }

    public long soumettre(Plage p) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO p1_plage (moniteur_id,debut,fin,disponible,motif,statut) VALUES (?,?,?,?,?,'EN_ATTENTE')")
                .params(p.moniteurId(), p.debut(), p.fin(), p.disponible(), p.motif()).update(cle, "id");
        return cle.getKey().longValue();
    }

    public void arbitrer(long id, Decision decision, long auteur) {
        jdbc.sql("UPDATE p1_plage SET statut=?, decideur_id=? WHERE id=?").params(decision.name(), auteur, id).update();
    }

    public void tracer(long auteur, String action, long cible, String detail) {
        jdbc.sql("INSERT INTO p1_journal (auteur_id,action,cible,detail) VALUES (?,?,?,?)")
                .params(auteur, action, cible, detail).update();
    }

    public List<Journal> journal(int page, int taille) {
        return jdbc.sql("SELECT * FROM p1_journal ORDER BY id DESC LIMIT ? OFFSET ?")
                .params(taille, (long) page * taille).query(Journal.class).list();
    }

    public List<Attente> attente(long creneau) {
        return jdbc.sql("SELECT * FROM p1_attente WHERE creneau_id=? ORDER BY id").param(creneau).query(Attente.class).list();
    }

    public void rejoindre(long eleve, long creneau) {
        jdbc.sql("INSERT INTO p1_attente (eleve_id,creneau_id) VALUES (?,?)").params(eleve, creneau).update();
    }

    public void retirer(long eleve, long creneau) {
        jdbc.sql("DELETE FROM p1_attente WHERE eleve_id=? AND creneau_id=?").params(eleve, creneau).update();
    }

    public boolean rappeler(long id, LocalDateTime debut, int heures) {
        return jdbc.sql("""
                INSERT INTO p1_rappel SELECT ?,?,? WHERE NOT EXISTS
                (SELECT 1 FROM p1_rappel WHERE lecon_id=? AND debut=? AND heures=?)
                """).params(id, debut, heures, id, debut, heures).update() == 1;
    }

    public void noter(long id, int seance, int moniteur, String commentaire) {
        try {
            jdbc.sql("INSERT INTO p1_avis VALUES (?,?,?,?)").param(id).param(seance).param(moniteur).param(commentaire).update();
        } catch (DuplicateKeyException e) {
            throw ErreurApi.conflit("AVIS_EXISTANT", "Un avis existe déjà pour cette leçon.", "id");
        }
    }

    public void produireCode(long id, String code, LocalDateTime expiration) {
        jdbc.sql("DELETE FROM p1_presence WHERE lecon_id=? AND verification IS NULL").param(id).update();
        try {
            jdbc.sql("INSERT INTO p1_presence VALUES (?,?,?,NULL)").params(id, code, expiration).update();
        } catch (DuplicateKeyException e) {
            throw ErreurApi.conflit("PRESENCE_VALIDEE", "Présence déjà confirmée.", "id");
        }
    }

    public boolean pointer(long id, String code, LocalDateTime maintenant) {
        return jdbc.sql("UPDATE p1_presence SET verification=?, code=NULL WHERE lecon_id=? AND code=? AND expiration>?")
                .params(maintenant,id,code,maintenant).update() == 1;
    }

    public void consentir(long id, boolean actif) {
        jdbc.sql("MERGE INTO p1_consentement KEY(lecon_id) VALUES (?,?)").params(id,actif).update();
    }

    public boolean consentement(long id) {
        return jdbc.sql("SELECT actif FROM p1_consentement WHERE lecon_id=?").param(id).query(Boolean.class).optional().orElse(false);
    }

    public List<Position> positions(long id) {
        return jdbc.sql("SELECT instant,latitude,longitude FROM p1_position WHERE lecon_id=? ORDER BY instant")
                .param(id).query(Position.class).list();
    }

    public void enregistrer(long id, Position p) {
        jdbc.sql("INSERT INTO p1_position (lecon_id,instant,latitude,longitude) VALUES (?,?,?,?)")
                .params(id,p.instant(),p.latitude(),p.longitude()).update();
    }

    public List<Releve> releves(long id) {
        return jdbc.sql("SELECT depart,kilometrage,carburant FROM p1_releve WHERE lecon_id=? ORDER BY depart DESC")
                .param(id).query(Releve.class).list();
    }

    public int kilometrage(long vehicule) {
        return jdbc.sql("SELECT kilometrage FROM p1_vehicule WHERE id=?").param(vehicule).query(Integer.class).single();
    }

    public void relever(long lecon, long vehicule, Releve r) {
        jdbc.sql("INSERT INTO p1_releve VALUES (?,?,?,?)").params(lecon,r.depart(),r.kilometrage(),r.carburant()).update();
        jdbc.sql("UPDATE p1_vehicule SET kilometrage=?,carburant=? WHERE id=?").params(r.kilometrage(),r.carburant(),vehicule).update();
    }

    public void annoter(long lecon, long moniteur, String texte) {
        jdbc.sql("MERGE INTO p1_note_privee KEY(lecon_id) VALUES (?,?,?)").params(lecon,moniteur,texte).update();
    }

    public Optional<String> annotation(long lecon, long moniteur) {
        return jdbc.sql("SELECT texte FROM p1_note_privee WHERE lecon_id=? AND moniteur_id=?")
                .params(lecon,moniteur).query(String.class).optional();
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
        jdbc.sql("UPDATE p1_lecon SET creneau_id = ?, revision=revision+1 WHERE id = ?").params(creneauId, leconId).update();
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

    public void alerter(long dest, String cle, String message) {
        if (jdbc.sql("INSERT INTO p1_alerte SELECT ?,? WHERE NOT EXISTS (SELECT 1 FROM p1_alerte WHERE destinataire=? AND cle=?)")
                .params(dest,cle,dest,cle).update() == 1) {
            jdbc.sql("INSERT INTO p1_notification (destinataire_id,message) VALUES (?,?)").params(dest,message).update();
        }
    }

    public void retirerAlerte(long dest, String cle) {
        jdbc.sql("DELETE FROM p1_alerte WHERE destinataire=? AND cle=?").params(dest,cle).update();
    }

    public void bilan(Blanc b) {
        jdbc.sql("INSERT INTO p1_blanc VALUES (?,?,?,?,?)")
                .params(b.leconId(),b.eleveId(),b.fautes(),b.observations(),b.reussi()).update();
    }

    public List<Blanc> bilans(long eleve) {
        return jdbc.sql("SELECT * FROM p1_blanc WHERE eleve_id=? ORDER BY lecon_id").param(eleve).query(Blanc.class).list();
    }

    public long planifier(LocalDateTime debut, String lieu, int capacite) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO p1_examen (debut,lieu,capacite) VALUES (?,?,?)").params(debut,lieu,capacite).update(cle,"id");
        return cle.getKey().longValue();
    }

    public List<Epreuve> examens() {
        return jdbc.sql("SELECT * FROM p1_examen ORDER BY debut,id").query(Epreuve.class).list();
    }

    public List<Candidat> candidats() {
        return jdbc.sql("SELECT * FROM p1_candidat ORDER BY examen_id,eleve_id").query(Candidat.class).list();
    }

    public void inscrire(long examen, long eleve) {
        jdbc.sql("INSERT INTO p1_candidat VALUES (?,?,'INSCRIT')").params(examen,eleve).update();
    }

    public void verdict(long examen, long eleve, String resultat) {
        jdbc.sql("UPDATE p1_candidat SET resultat=? WHERE examen_id=? AND eleve_id=?").params(resultat,examen,eleve).update();
    }

    public List<Notification> notifications(long destinataireId) {
        return jdbc.sql("""
                SELECT id, lecon_id, message, date_envoi FROM p1_notification
                WHERE destinataire_id = ? ORDER BY id DESC
                """).param(destinataireId).query(Notification.class).list();
    }

    public void changerStatut(long id, Statut statut, LocalDateTime debutReel, LocalDateTime finReelle) {
        jdbc.sql("UPDATE p1_lecon SET statut = ?, debut_reel = ?, fin_reelle = ?, revision=revision+1 WHERE id = ?")
                .param(statut.name()).param(debutReel).param(finReelle).param(id).update();
    }

    public void evaluer(Evaluation e) {
        try {
            jdbc.sql("INSERT INTO p1_evaluation (lecon_id, competence, niveau, commentaire) VALUES (?, ?, ?, ?)")
                    .param(e.leconId()).param(e.competence()).param(e.niveau()).param(e.commentaire()).update();
            jdbc.sql("UPDATE p1_lecon SET revision=revision+1 WHERE id=?").param(e.leconId()).update();
        } catch (DuplicateKeyException ex) {
            throw ErreurApi.conflit("DEJA_EVALUEE", "Cette compétence a déjà été évaluée.", "competence");
        }
    }

    public List<Evaluation> evaluations(long eleveId) {
        return jdbc.sql("""
                SELECT e.lecon_id, e.competence, e.niveau, e.commentaire
                FROM p1_evaluation e JOIN p1_lecon l ON l.id = e.lecon_id
                JOIN p1_creneau c ON c.id=l.creneau_id
                WHERE l.eleve_id = ? ORDER BY c.debut, l.id, e.competence
                """).param(eleveId).query(Evaluation.class).list();
    }
}
