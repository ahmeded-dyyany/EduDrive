package ma.ensmr.edudrive.planning;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.stream.Collectors;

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
    default void verrouillerReservation(long eleve, long creneau) { verrouiller(); }

    default List<Lecon> chevauchements(Creneau c, long eleve) { return lecons(); }

    default List<Creneau> offres(long eleve, LocalDateTime minimum, LocalDate date, Long moniteur,
                                 String type, Integer duree) {
        var occupations = lecons();
        return creneaux().stream().filter(Creneau::disponible)
                .filter(c -> !c.debut().isBefore(minimum))
                .filter(c -> date == null || date.equals(c.debut().toLocalDate()))
                .filter(c -> moniteur == null || moniteur == c.moniteurId())
                .filter(c -> type == null || type.equalsIgnoreCase(c.type()))
                .filter(c -> duree == null || duree == c.dureeMinutes())
                .filter(c -> ReservationService.conflit(c, eleve, occupations) == null).toList();
    }

    default List<Lecon> agenda(Long eleve, Long moniteur, Long vehicule, LocalDate date) {
        return lecons().stream()
                .filter(l -> eleve == null || eleve == l.eleveId())
                .filter(l -> moniteur == null || moniteur == l.creneau().moniteurId())
                .filter(l -> vehicule == null || vehicule == l.creneau().vehiculeId())
                .filter(l -> date == null || date.equals(l.creneau().debut().toLocalDate())).toList();
    }

    default Map<Statut, Long> totaux(LocalDate debut, LocalDate fin) {
        return lecons().stream()
                .filter(l -> debut == null || !l.creneau().debut().toLocalDate().isBefore(debut))
                .filter(l -> fin == null || !l.creneau().debut().toLocalDate().isAfter(fin))
                .collect(Collectors.groupingBy(Lecon::statut, Collectors.counting()));
    }

    List<Creneau> creneaux();
    Optional<Creneau> creneau(long id);
    List<Lecon> lecons();
    Optional<Lecon> lecon(long id);
    Optional<Lecon> parOperation(long eleveId, String operationId);
    List<Forfait> forfaits();
    Optional<Forfait> forfait(long eleveId);
    List<Modele> modeles();
    void attribuer(Forfait forfait);
    default void attribuer(Forfait forfait, long modeleId) { attribuer(forfait); }

    default List<Forfait> soldes(boolean epuises, LocalDate echeance) {
        return forfaits().stream()
                .filter(f -> !epuises || f.soldeMinutes() <= 0)
                .filter(f -> echeance == null || !f.finValidite().isAfter(echeance)).toList();
    }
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
