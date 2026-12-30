package ma.ensmr.edudrive.planning;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// Contrat de persistance. L'adaptateur H2 est limité au profil p1.
public interface Planning {
    enum Statut { CONFIRMEE, EN_COURS, TERMINEE, ANNULEE, ABSENT }

    record Creneau(long id, LocalDateTime debut, int dureeMinutes, String type,
                   long moniteurId, long vehiculeId, String lieu, boolean disponible) {
        public LocalDateTime fin() { return debut.plusMinutes(dureeMinutes); }
    }

    record Lecon(long id, long eleveId, Creneau creneau, long creneauReserve, String operationId,
                 Statut statut, LocalDateTime debutReel, LocalDateTime finReelle) {}

    record Modele(long id, String nom, int minutes, int examensBlancs, int jours) {}
    record Forfait(long eleveId, int soldeMinutes, LocalDate finValidite, int minutesInitiales, int examensBlancs) {}
    record Derogation(long eleveId, String operationId, long creneauId, int manqueMinutes,
                      long secretaireId, String motif) {}
    record Vehicule(long id, String immatriculation) {}
    record Evaluation(long leconId, String competence, int niveau, String commentaire) {}
    enum Decision { EN_ATTENTE, ACCEPTEE, REFUSEE, PROPOSEE }
    record Modification(long id, long leconId, long auteurId, long initialId, long cibleId,
                        String motif, Decision statut, String reponse, Long decideurId, LocalDateTime creeLe) {
        boolean ouverte() { return statut == Decision.EN_ATTENTE || statut == Decision.PROPOSEE; }
    }
    record Notification(long id, long leconId, String message, LocalDateTime dateEnvoi) {}
    record Mouvement(Long leconId, String nature, int minutes, LocalDateTime dateMouvement, Long auteurId, String motif) {}

    void verrouiller();
    List<Creneau> creneaux();
    Optional<Creneau> creneau(long id);
    List<Lecon> lecons();
    Optional<Lecon> lecon(long id);
    Optional<Lecon> parOperation(long eleveId, String operationId);
    List<Forfait> forfaits();
    Optional<Forfait> forfait(long eleveId);
    List<Modele> modeles();
    void attribuer(Forfait forfait);
    void prolonger(long eleveId, LocalDate fin);
    void ajuster(long eleveId, int minutes, String nature, long auteur, String motif);
    void autoriser(Derogation derogation);
    Optional<Derogation> derogation(long eleveId, String operationId);
    List<Vehicule> vehiculesDisponibles();
    long confirmer(long eleveId, long creneauId, String operationId);
    void mouvement(long eleveId, long leconId, String nature, int minutes);
    List<Mouvement> mouvements(long eleveId);
    void reporter(long leconId, long creneauId);
    long demander(long leconId, long auteurId, long initialId, long cibleId, String motif);
    List<Modification> modifications();
    Optional<Modification> modification(long id);
    void decider(long id, Decision statut, long cibleId, String reponse, Long decideurId);
    void notifier(long destinataireId, long leconId, String message);
    List<Notification> notifications(long destinataireId);
    void changerStatut(long id, Statut statut, LocalDateTime debutReel, LocalDateTime finReelle);
    void evaluer(Evaluation evaluation);
    List<Evaluation> evaluations(long eleveId);
}
