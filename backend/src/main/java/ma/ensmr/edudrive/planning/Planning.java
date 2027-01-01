package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.stream.Collectors;

// Contrat de persistance. L'adaptateur H2 est limité au profil p1.
public interface Planning {
    enum Statut { DEMANDEE, PLANIFIEE, CONFIRMEE, EN_COURS, TERMINEE, ANNULEE, ABSENT }

    default int delaiReservation(int defaut) { return defaut; }
    default boolean flash(long eleve, long creneau) { return false; }
    default void inviter(long eleve, long creneau) { }
    default void cloreFlash(long creneau) { }
    default java.util.Set<String> proches(String lieu) { return java.util.Set.of(); }

    record Creneau(long id, LocalDateTime debut, int dureeMinutes, String type,
                   long moniteurId, long vehiculeId, String lieu, boolean disponible) {
        public LocalDateTime fin() { return debut.plusMinutes(dureeMinutes); }
    }

    record Lecon(long id, long eleveId, Creneau creneau, long creneauReserve, String operationId,
                 Statut statut, LocalDateTime debutReel, LocalDateTime finReelle, long revision) {}

    record Competence(String domaine, String intitule, String nom) {}
    List<Competence> competences();
    default Optional<Long> referent(long eleve) { return Optional.empty(); }
    default boolean compatible(long eleve, Creneau c) { return true; }

    record Modele(long id, String nom, int minutes, int examensBlancs, int jours) {}
    record Forfait(long eleveId, int soldeMinutes, LocalDate finValidite, int minutesInitiales, int examensBlancs) {
        public String getSoldeAffiche() {
            long minutes = Math.abs((long) soldeMinutes);
            return (soldeMinutes < 0 ? "-" : "") + (minutes / 60) + " h " + (minutes % 60) + " min";
        }
    }
    record Derogation(long eleveId, String operationId, long creneauId, int manqueMinutes,
                      long secretaireId, String motif) {}
    record Vehicule(long id, String immatriculation, String categorie, String boite, String etat) {}
    record Plage(long id, long moniteurId, LocalDateTime debut, LocalDateTime fin, boolean disponible,
                 String motif, Decision statut, Long decideurId) {}
    record Journal(long id, long auteurId, String action, long cible, String detail, LocalDateTime dateAction) {}
    record Attente(long id, long eleveId, long creneauId) {}
    record Evaluation(long leconId, String competence, int niveau, String commentaire) {}
    enum Decision { EN_ATTENTE, ACCEPTEE, REFUSEE, PROPOSEE }
    record Modification(long id, long leconId, long auteurId, long initialId, long cibleId,
                        String motif, Decision statut, String reponse, Long decideurId, LocalDateTime creeLe) {
        boolean ouverte() { return statut == Decision.EN_ATTENTE || statut == Decision.PROPOSEE; }
    }
    record Notification(long id, Long leconId, String message, LocalDateTime dateEnvoi, boolean lue) {}
    record Mouvement(Long leconId, String nature, int minutes, LocalDateTime dateMouvement, Long auteurId, String motif) {}

    record Operation(long leconId, long revision, String contenu) {}
    long revision(long lecon);
    Optional<Operation> operation(long moniteur, String operationId);
    void memoriser(long moniteur, String operationId, Operation operation);
    void verrouiller();
    default void verrouillerReservation(long eleve, long creneau) { verrouiller(); }

    default List<Lecon> chevauchements(Creneau c, long eleve) { return lecons(); }

    default ErreurApi conflit(Creneau c, long eleve, Long ignorer) {
        var autres = chevauchements(c, eleve).stream().filter(l -> ignorer == null || l.id() != ignorer).toList();
        return ReservationService.conflit(c, eleve, autres, true);
    }

    default List<Creneau> offres(long eleve, LocalDateTime minimum, LocalDate date, Long moniteur,
                                 String type, Integer duree) {
        var occupations = lecons();
        return creneaux().stream().filter(Creneau::disponible)
                .filter(c -> !c.debut().isBefore(minimum))
                .filter(c -> date == null || date.equals(c.debut().toLocalDate()))
                .filter(c -> moniteur == null || moniteur == c.moniteurId())
                .filter(c -> type == null || type.equalsIgnoreCase(c.type()))
                .filter(c -> duree == null || duree == c.dureeMinutes())
                .filter(c -> ReservationService.conflit(c, eleve, occupations, true) == null).toList();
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
    List<Vehicule> parc();
    void etatVehicule(long id, String etat);
    long publier(Creneau c);
    List<Plage> plages();
    long soumettre(Plage plage);
    void arbitrer(long id, Decision decision, long auteur);
    void tracer(long auteur, String action, long cible, String detail);
    List<Journal> journal(int page, int taille);
    List<Attente> attente(long creneau);
    void rejoindre(long eleve, long creneau);
    void retirer(long eleve, long creneau);
    boolean rappeler(long id, LocalDateTime debut, int heures);
    void noter(long id, int seance, int moniteur, String commentaire);
    void produireCode(long id, String code, LocalDateTime expiration);
    boolean pointer(long id, String code, LocalDateTime maintenant);
    record Position(LocalDateTime instant, double latitude, double longitude) {}
    record Releve(boolean depart, int kilometrage, int carburant) {}
    void consentir(long id, boolean actif);
    boolean consentement(long id);
    List<Position> positions(long id);
    void enregistrer(long id, Position point);
    List<Releve> releves(long id);
    int kilometrage(long vehicule);
    void relever(long lecon, long vehicule, Releve releve);
    void annoter(long lecon, long moniteur, String texte);
    Optional<String> annotation(long lecon, long moniteur);
    long confirmer(long eleveId, long creneauId, String operationId);
    void mouvement(long eleveId, long leconId, String nature, int minutes);
    List<Mouvement> mouvements(long eleveId);
    void reporter(long leconId, long creneauId);
    long demander(long leconId, long auteurId, long initialId, long cibleId, String motif);
    List<Modification> modifications();
    Optional<Modification> modification(long id);
    void decider(long id, Decision statut, long cibleId, String reponse, Long decideurId);
    void notifier(long destinataireId, long leconId, String message);
    void alerter(long destinataire, String cle, String message);
    void retirerAlerte(long destinataire, String cle);
    default void rappelerPieces(LocalDate date, int jours) {}
    record Epreuve(long id, LocalDateTime debut, String lieu, int capacite) {}
    record Candidat(long examenId, long eleveId, String resultat) {}
    record Blanc(long leconId, long eleveId, int fautes, String observations, boolean reussi) {}
    void bilan(Blanc b);
    List<Blanc> bilans(long eleve);
    long planifier(LocalDateTime debut, String lieu, int capacite);
    List<Epreuve> examens();
    List<Candidat> candidats();
    void inscrire(long examen, long eleve);
    void verdict(long examen, long eleve, String resultat);
    List<Notification> notifications(long destinataireId);
    void changerStatut(long id, Statut statut, LocalDateTime debutReel, LocalDateTime finReelle);
    void evaluer(Evaluation evaluation);
    List<Evaluation> evaluations(long eleveId);
}
