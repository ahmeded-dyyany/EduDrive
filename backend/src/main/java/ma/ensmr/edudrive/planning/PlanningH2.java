package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("p1 & !postgres")
class PlanningH2 extends PlanningJdbc {
    PlanningH2(JdbcClient jdbc) {
        super(jdbc);
    }

    protected String table(String nom) { return "p1_" + nom; }
    protected String disponibilite() { return "v.disponible"; }

    public void verrouiller() {
        jdbc.sql("SELECT id FROM p1_verrou WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }

    public Optional<Operation> operation(long moniteur, String operationId) {
        return sql("SELECT lecon_id,revision,contenu FROM edu_synchro WHERE moniteur_id=? AND operation_id=?")
                .params(moniteur,operationId).query(Operation.class).optional();
    }

    public void memoriser(long moniteur, String operationId, Operation op) {
        sql("INSERT INTO edu_synchro (moniteur_id,operation_id,lecon_id,revision,contenu) VALUES (?,?,?,?,?)")
                .params(moniteur,operationId,op.leconId(),op.revision(),op.contenu()).update();
    }

    public List<Vehicule> vehiculesDisponibles() {
        return sql("SELECT id, immatriculation, categorie, boite, etat FROM edu_vehicule WHERE disponible ORDER BY id")
                .query(Vehicule.class).list();
    }

    public List<Vehicule> parc() {
        return sql("SELECT id, immatriculation, categorie, boite, etat FROM edu_vehicule ORDER BY id")
                .query(Vehicule.class).list();
    }

    public void etatVehicule(long id, String etat) {
        sql("UPDATE edu_vehicule SET etat=?, disponible=? WHERE id=?")
                .params(etat, etat.equals("DISPONIBLE"), id).update();
    }

    public long publier(Creneau c) {
        var cle = new GeneratedKeyHolder();
        sql("INSERT INTO edu_creneau (debut,duree_minutes,type_lecon,moniteur_id,vehicule_id,lieu) VALUES (?,?,?,?,?,?)")
                .params(c.debut(), c.dureeMinutes(), c.type(), c.moniteurId(), c.vehiculeId(), c.lieu()).update(cle, "id");
        return cle.getKey().longValue();
    }

    public List<Plage> plages() {
        return sql("SELECT * FROM edu_plage ORDER BY debut,id").query(Plage.class).list();
    }

    public long soumettre(Plage p) {
        var cle = new GeneratedKeyHolder();
        sql("INSERT INTO edu_plage (moniteur_id,debut,fin,disponible,motif,statut) VALUES (?,?,?,?,?,'EN_ATTENTE')")
                .params(p.moniteurId(), p.debut(), p.fin(), p.disponible(), p.motif()).update(cle, "id");
        return cle.getKey().longValue();
    }

    public void arbitrer(long id, Decision decision, long auteur) {
        sql("UPDATE edu_plage SET statut=?, decideur_id=? WHERE id=?").params(decision.name(), auteur, id).update();
    }

    @Override
    public void ajuster(long eleve, int minutes, String nature, long auteur, String motif) {
        super.ajuster(eleve,minutes,nature,auteur,motif);
        if (!nature.equals("ATTRIBUTION")) tracer(auteur,nature,eleve,motif);
    }

    public void tracer(long auteur, String action, long cible, String detail) {
        sql("INSERT INTO edu_journal (auteur_id,action,cible,detail) VALUES (?,?,?,?)")
                .params(auteur, action, cible, detail).update();
    }

    public List<Journal> journal(int page, int taille) {
        return sql("SELECT * FROM edu_journal ORDER BY id DESC LIMIT ? OFFSET ?")
                .params(taille, (long) page * taille).query(Journal.class).list();
    }

    public void noter(long id, int seance, int moniteur, String commentaire) {
        try {
            sql("INSERT INTO edu_avis (lecon_id,seance,moniteur,commentaire) VALUES (?,?,?,?)").param(id).param(seance).param(moniteur).param(commentaire).update();
        } catch (DuplicateKeyException e) {
            throw ErreurApi.conflit("AVIS_EXISTANT", "Un avis existe déjà pour cette leçon.", "id");
        }
    }

    public void produireCode(long id, String code, LocalDateTime expiration) {
        sql("DELETE FROM edu_presence WHERE lecon_id=? AND verification IS NULL").param(id).update();
        try {
            sql("INSERT INTO edu_presence VALUES (?,?,?,NULL)").params(id, code, expiration).update();
        } catch (DuplicateKeyException e) {
            throw ErreurApi.conflit("PRESENCE_VALIDEE", "Présence déjà confirmée.", "id");
        }
    }

    public boolean pointer(long id, String code, LocalDateTime maintenant) {
        return sql("UPDATE edu_presence SET verification=?, code=NULL WHERE lecon_id=? AND code=? AND expiration>?")
                .params(maintenant,id,code,maintenant).update() == 1;
    }

    public boolean consentement(long id) {
        return sql("SELECT actif FROM edu_consentement WHERE lecon_id=?").param(id).query(Boolean.class).optional().orElse(false);
    }

    public List<Position> positions(long id) {
        return sql("SELECT instant,latitude,longitude FROM edu_position WHERE lecon_id=? ORDER BY instant")
                .param(id).query(Position.class).list();
    }

    public void enregistrer(long id, Position p) {
        sql("INSERT INTO edu_position (lecon_id,instant,latitude,longitude) VALUES (?,?,?,?)")
                .params(id,p.instant(),p.latitude(),p.longitude()).update();
    }

    public List<Releve> releves(long id) {
        return sql("SELECT depart,kilometrage,carburant FROM edu_releve WHERE lecon_id=? ORDER BY depart DESC")
                .param(id).query(Releve.class).list();
    }

    public int kilometrage(long vehicule) {
        return sql("SELECT kilometrage FROM edu_vehicule WHERE id=?").param(vehicule).query(Integer.class).single();
    }

    public void relever(long lecon, long vehicule, Releve r) {
        sql("INSERT INTO edu_releve VALUES (?,?,?,?)").params(lecon,r.depart(),r.kilometrage(),r.carburant()).update();
        sql("UPDATE edu_vehicule SET kilometrage=?,carburant=? WHERE id=?").params(r.kilometrage(),r.carburant(),vehicule).update();
    }

    public void consentir(long id, boolean actif) {
        jdbc.sql("MERGE INTO p1_consentement KEY(lecon_id) VALUES (?,?)").params(id, actif).update();
    }

    public void annoter(long lecon, long moniteur, String texte) {
        jdbc.sql("MERGE INTO p1_note_privee KEY(lecon_id) VALUES (?,?,?)").params(lecon, moniteur, texte).update();
    }
}
