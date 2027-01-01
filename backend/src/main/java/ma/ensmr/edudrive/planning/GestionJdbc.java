package ma.ensmr.edudrive.planning;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

abstract class GestionJdbc {
    record Signalement(long id, long auteur, long leconId, Long vehiculeId, String nature,
                       String gravite, String description, String statut) {}
    record Message(long id, long leconId, long auteur, String texte, LocalDateTime envoi) {}
    record Echeance(long vehiculeId, String nature, LocalDate dateLimite, Integer kmLimite) {}

    protected final JdbcClient jdbc;

    GestionJdbc(JdbcClient jdbc) { this.jdbc = jdbc; }

    abstract long declarer(long auteur, long lecon, Long vehicule, String nature, String gravite, String description);
    abstract Optional<Signalement> signalement(long id);
    abstract List<Signalement> signalements();
    abstract void avancer(long id, String statut);
    abstract List<Message> fil(long lecon);
    abstract void ecrire(long lecon, long auteur, String texte);
    abstract void enregistrer(Echeance e);
    abstract List<Echeance> echeances(long vehicule);
}
