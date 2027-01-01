package ma.ensmr.edudrive.planning;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static ma.ensmr.edudrive.planning.Planning.*;

final class DemandesJdbc {
    private final Function<String, JdbcClient.StatementSpec> requete;

    DemandesJdbc(Function<String, JdbcClient.StatementSpec> requete) {
        this.requete = requete;
    }

    public long demander(long leconId, long auteurId, long initialId, long cibleId, String motif) {
        var cle = new GeneratedKeyHolder();
        requete.apply("""
                INSERT INTO edu_modification (lecon_id, auteur_id, initial_id, cible_id, motif, statut)
                VALUES (?, ?, ?, ?, ?, 'EN_ATTENTE')
                """).params(leconId, auteurId, initialId, cibleId, motif).update(cle, "id");
        return cle.getKey().longValue();
    }

    public List<Modification> modifications() {
        return requete.apply("SELECT * FROM edu_modification ORDER BY id DESC").query(Modification.class).list();
    }

    public Optional<Modification> modification(long id) {
        return requete.apply("SELECT * FROM edu_modification WHERE id = ?").param(id).query(Modification.class).optional();
    }

    public void decider(long id, Decision statut, long cibleId, String reponse, Long decideurId) {
        requete.apply("UPDATE edu_modification SET statut=?, cible_id=?, reponse=?, decideur_id=? WHERE id=?")
                .param(statut.name()).param(cibleId).param(reponse).param(decideurId).param(id).update();
    }

    public void notifier(long destinataireId, long leconId, String message) {
        requete.apply("INSERT INTO edu_notification (destinataire_id, lecon_id, message) VALUES (?, ?, ?)")
                .params(destinataireId, leconId, message).update();
    }

    public List<Notification> notifications(long destinataireId) {
        return requete.apply("""
                SELECT id, lecon_id, message, date_envoi, false AS lue FROM edu_notification
                WHERE destinataire_id = ? ORDER BY id DESC
                """).param(destinataireId).query(Notification.class).list();
    }
}
