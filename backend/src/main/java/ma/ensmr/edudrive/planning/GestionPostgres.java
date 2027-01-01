package ma.ensmr.edudrive.planning;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Profile("postgres")
class GestionPostgres extends GestionJdbc {
    private final ma.ensmr.edudrive.persistence.Messagerie messages;

    GestionPostgres(JdbcClient jdbc, ma.ensmr.edudrive.persistence.Messagerie messages) {
        super(jdbc);
        this.messages = messages;
    }

    long declarer(long auteur, long lecon, Long vehicule, String nature, String gravite, String description) {
        return jdbc.sql("""
                INSERT INTO signalement (auteur_id,lecon_id,vehicule_id,nature,gravite,objet,statut)
                VALUES (?,?,?,?,?,?,'DECLARE') RETURNING id
                """).param(auteur).param(lecon).param(vehicule).param(nature).param(gravite).param(description)
                .query(Long.class).single();
    }

    private static final String SIGNALEMENTS = """
            SELECT id, auteur_id AS auteur, lecon_id, vehicule_id, nature, gravite, objet AS description, statut
            FROM signalement
            """;

    Optional<Signalement> signalement(long id) {
        return jdbc.sql(SIGNALEMENTS + " WHERE id = ?").param(id).query(Signalement.class).optional();
    }

    List<Signalement> signalements() {
        return jdbc.sql(SIGNALEMENTS + " ORDER BY id DESC").query(Signalement.class).list();
    }

    void avancer(long id, String statut) {
        jdbc.sql("UPDATE signalement SET statut = ? WHERE id = ?").params(statut,id).update();
    }

    List<Message> fil(long lecon) {
        return jdbc.sql("""
                SELECT id, lecon_id, auteur_id AS auteur, texte, envoi AT TIME ZONE 'Africa/Casablanca' AS envoi
                FROM message WHERE lecon_id = ? ORDER BY id
                """).param(lecon).query(Message.class).list();
    }

    void ecrire(long lecon, long auteur, String texte) {
        long destinataire = jdbc.sql("""
                SELECT CASE WHEN eleve_id = ? THEN moniteur_id ELSE eleve_id END
                FROM reservation WHERE id = ?
                """).params(auteur,lecon).query(Long.class).single();
        messages.envoyer(auteur,destinataire,lecon,null,texte);
    }

    void enregistrer(Echeance e) {
        jdbc.sql("""
                INSERT INTO entretien (vehicule_id,nature,echeance,prochain_km,regle) VALUES (?,?,?,?,true)
                ON CONFLICT (vehicule_id,nature) WHERE regle DO UPDATE
                SET echeance = excluded.echeance, prochain_km = excluded.prochain_km
                """).param(e.vehiculeId()).param(e.nature()).param(e.dateLimite()).param(e.kmLimite()).update();
    }

    List<Echeance> echeances(long vehicule) {
        return jdbc.sql("""
                SELECT vehicule_id, nature, echeance AS date_limite, prochain_km AS km_limite
                FROM entretien WHERE vehicule_id = ? AND regle ORDER BY nature
                """).param(vehicule).query(Echeance.class).list();
    }
}
