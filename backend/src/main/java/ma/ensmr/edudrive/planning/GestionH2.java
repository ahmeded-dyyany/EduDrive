package ma.ensmr.edudrive.planning;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("p1")
class GestionH2 {
    record Signalement(long id, long auteur, long leconId, Long vehiculeId, String nature,
                       String gravite, String description, String statut) {}
    record Message(long id, long leconId, long auteur, String texte, LocalDateTime envoi) {}
    record Echeance(long vehiculeId, String nature, LocalDate dateLimite, Integer kmLimite) {}

    private final JdbcClient jdbc;

    GestionH2(JdbcClient jdbc) { this.jdbc=jdbc; }

    long declarer(long auteur,long lecon,Long vehicule,String nature,String gravite,String description) {
        var cle = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO p1_signalement (auteur,lecon_id,vehicule_id,nature,gravite,description,statut)
                VALUES (?,?,?,?,?,?,'DECLARE')
                """).param(auteur).param(lecon).param(vehicule).param(nature).param(gravite).param(description).update(cle,"id");
        return cle.getKey().longValue();
    }

    Optional<Signalement> signalement(long id) {
        return jdbc.sql("SELECT * FROM p1_signalement WHERE id=?").param(id).query(Signalement.class).optional();
    }

    List<Signalement> signalements() {
        return jdbc.sql("SELECT * FROM p1_signalement ORDER BY id DESC").query(Signalement.class).list();
    }

    void avancer(long id,String statut) {
        jdbc.sql("UPDATE p1_signalement SET statut=? WHERE id=?").params(statut,id).update();
    }

    List<Message> fil(long lecon) {
        return jdbc.sql("SELECT * FROM p1_message WHERE lecon_id=? ORDER BY id").param(lecon).query(Message.class).list();
    }

    void ecrire(long lecon,long auteur,String texte) {
        jdbc.sql("INSERT INTO p1_message (lecon_id,auteur,texte) VALUES (?,?,?)").params(lecon,auteur,texte).update();
    }

    void enregistrer(Echeance e) {
        jdbc.sql("MERGE INTO p1_echeance KEY(vehicule_id,nature) VALUES (?,?,?,?)")
                .param(e.vehiculeId()).param(e.nature()).param(e.dateLimite()).param(e.kmLimite()).update();
    }

    List<Echeance> echeances(long vehicule) {
        return jdbc.sql("SELECT * FROM p1_echeance WHERE vehicule_id=? ORDER BY nature")
                .param(vehicule).query(Echeance.class).list();
    }
}
