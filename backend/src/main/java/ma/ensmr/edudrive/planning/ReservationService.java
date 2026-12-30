package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static ma.ensmr.edudrive.planning.Planning.*;

@Service
@Profile("p1")
class ReservationService {
    private final Planning planning;
    private final Clock horloge;
    private final int delaiJours;

    ReservationService(Planning planning, Clock horloge, @Value("${edudrive.zone}") String zone,
                       @Value("${edudrive.delai-jours}") int delaiJours) {
        this.planning = planning;
        this.horloge = horloge.withZone(ZoneId.of(zone));
        this.delaiJours = delaiJours;
    }

    record Confirmation(long id, Statut statut, int dureeMinutes, int soldeMinutes) {}
    record Resultat(Confirmation confirmation, boolean nouvelle) {}
    record Annulation(long id, Statut statut, int remboursementMinutes, int soldeMinutes) {}

    @Transactional(readOnly = true)
    List<Creneau> disponibles(long eleve, LocalDate date, Long moniteurId, String type, Integer dureeMinutes) {
        List<Lecon> lecons = planning.lecons();
        LocalDateTime minimum = LocalDateTime.now(horloge).plusDays(delaiJours);
        return planning.creneaux().stream()
                .filter(Creneau::disponible)
                .filter(c -> !c.debut().isBefore(minimum))
                .filter(c -> date == null || date.equals(c.debut().toLocalDate()))
                .filter(c -> moniteurId == null || moniteurId == c.moniteurId())
                .filter(c -> type == null || type.equalsIgnoreCase(c.type()))
                .filter(c -> dureeMinutes == null || dureeMinutes == c.dureeMinutes())
                .filter(c -> conflit(c, eleve, lecons) == null)
                .toList();
    }

    @Transactional
    Resultat reserver(long eleve, ReservationController.Demande demande) {
        planning.verrouiller();
        Creneau c = planning.creneau(demande.creneauId()).orElseThrow(() -> ErreurApi.introuvable("creneauId"));
        if (c.moniteurId() != demande.moniteurId() || c.vehiculeId() != demande.vehiculeId()
                || c.dureeMinutes() != demande.dureeMinutes()) {
            throw ErreurApi.refus("CRENEAU_INCOHERENT", "Les détails ne correspondent pas au créneau.", "creneauId");
        }

        var ancienne = planning.parOperation(eleve, demande.operationId());
        if (ancienne.isPresent()) {
            Lecon l = ancienne.get();
            if (l.creneauReserve() != c.id()) {
                throw ErreurApi.conflit("OPERATION_REUTILISEE", "Cet identifiant désigne une autre demande.", "operationId");
            }
            return new Resultat(new Confirmation(l.id(), l.statut(), l.creneau().dureeMinutes(), forfait(eleve).soldeMinutes()), false);
        }

        int reste = calculerSolde(eleve, c, null);
        var autorisation = planning.derogation(eleve, demande.operationId());
        if (autorisation.isPresent() && autorisation.get().creneauId() != c.id()) {
            throw ErreurApi.conflit("DEROGATION_INCOMPATIBLE", "La dérogation concerne un autre créneau.", "operationId");
        }
        if (reste < 0 && (autorisation.isEmpty() || autorisation.get().manqueMinutes() < -reste)) {
            throw soldeInsuffisant();
        }
        long id = planning.confirmer(eleve, c.id(), demande.operationId());
        planning.mouvement(eleve, id, "DEBIT", -c.dureeMinutes());
        return new Resultat(new Confirmation(id, Statut.CONFIRMEE, c.dureeMinutes(), reste), true);
    }

    // Même validation à la réservation, au report et à la décision du secrétariat.
    void verifierReport(Lecon initiale, Creneau c) {
        int reste = calculerSolde(initiale.eleveId(), c, initiale);
        if (reste < Math.min(0, forfait(initiale.eleveId()).soldeMinutes())) throw soldeInsuffisant();
    }

    private ErreurApi soldeInsuffisant() {
        return ErreurApi.refus("SOLDE_INSUFFISANT", "Le forfait ne couvre pas cette durée.", "dureeMinutes");
    }

    int calculerSolde(long eleve, Creneau c, Lecon initiale) {
        if (c.debut().isBefore(LocalDateTime.now(horloge).plusDays(delaiJours))) {
            throw ErreurApi.refus("DELAI_INSUFFISANT", "Réservez au moins " + delaiJours + " jours à l’avance.", "creneauId");
        }
        if (!c.disponible()) {
            throw ErreurApi.conflit("VEHICULE_INDISPONIBLE", "Ce véhicule est indisponible.", "vehiculeId");
        }
        var autres = planning.lecons().stream()
                .filter(l -> initiale == null || l.id() != initiale.id()).toList();
        ErreurApi conflit = conflit(c, eleve, autres);
        if (conflit != null) throw conflit;

        Forfait forfait = forfait(eleve);
        if (c.debut().toLocalDate().isAfter(forfait.finValidite())) {
            throw ErreurApi.refus("FORFAIT_EXPIRE", "Le forfait ne couvre pas la date de la leçon.", null);
        }
        int credit = initiale == null ? 0 : initiale.creneau().dureeMinutes();
        return forfait.soldeMinutes() + credit - c.dureeMinutes();
    }

    // Intervalles [début, fin). Une séance peut commencer exactement à la fin de la précédente.
    private ErreurApi conflit(Creneau c, long eleve, List<Lecon> lecons) {
        for (Lecon l : lecons) {
            Creneau autre = l.creneau();
            if (l.statut() == Statut.ANNULEE || !c.debut().isBefore(autre.fin()) || !autre.debut().isBefore(c.fin())) {
                continue;
            }
            if (l.eleveId() == eleve) {
                return ErreurApi.conflit("ELEVE_OCCUPE", "Vous avez déjà une leçon sur cette plage.", "creneauId");
            }
            if (autre.moniteurId() == c.moniteurId()) {
                return ErreurApi.conflit("MONITEUR_OCCUPE", "Le moniteur est déjà réservé sur cette plage.", "moniteurId");
            }
            if (autre.vehiculeId() == c.vehiculeId()) {
                return ErreurApi.conflit("VEHICULE_OCCUPE", "Le véhicule est déjà réservé sur cette plage.", "vehiculeId");
            }
        }
        return null;
    }

    Forfait forfait(long eleve) {
        return planning.forfait(eleve).orElseThrow(() -> ErreurApi.refus("FORFAIT_ABSENT", "Aucun forfait attribué.", null));
    }

    @Transactional
    Annulation annuler(long auteur, long id, String exception) {
        planning.verrouiller();
        Lecon l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        long eleve = l.eleveId();
        if (exception == null && eleve != auteur) throw ErreurApi.interdit();
        LocalDateTime maintenant = LocalDateTime.now(horloge);
        if (l.statut() != Statut.CONFIRMEE || !maintenant.isBefore(l.creneau().debut())) {
            throw ErreurApi.conflit("ANNULATION_IMPOSSIBLE", "La leçon ne peut plus être annulée.", "id");
        }
        int remboursement = exception == null ? remboursement(maintenant, l.creneau()) : l.creneau().dureeMinutes();
        planning.changerStatut(id, Statut.ANNULEE, null, null);
        if (remboursement > 0) {
            String nature = exception == null ? "REMBOURSEMENT" : "REMBOURSEMENT_" + exception;
            planning.mouvement(eleve, id, nature, remboursement);
        }
        planning.modifications().stream().filter(m -> m.leconId() == id && m.ouverte())
                .forEach(m -> planning.decider(m.id(), Decision.REFUSEE, m.cibleId(), "Leçon annulée", null));
        String message = "Leçon annulée" + (exception == null ? "" : " pour " + exception);
        planning.notifier(eleve, id, message);
        planning.notifier(l.creneau().moniteurId(), id, message);
        return new Annulation(id, Statut.ANNULEE, remboursement, forfait(eleve).soldeMinutes());
    }

    static int remboursement(LocalDateTime maintenant, Creneau c) {
        return Duration.between(maintenant, c.debut()).compareTo(Duration.ofHours(24)) >= 0 ? c.dureeMinutes() : 0;
    }
}
