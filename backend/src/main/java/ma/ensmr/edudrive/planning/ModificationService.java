package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static ma.ensmr.edudrive.planning.Planning.*;

@Service
@Profile("p1")
class ModificationService {
    private final Planning planning;
    private final ReservationService reservations;
    private final Clock horloge;

    ModificationService(Planning planning, ReservationService reservations, Clock horloge,
                        @Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.reservations = reservations;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    @Transactional
    Modification demander(long auteur, Role role, long leconId, long cibleId, String motif, boolean direct) {
        planning.verrouiller();
        Lecon lecon = lecon(leconId);
        if (!participant(lecon, auteur, role)) throw ErreurApi.interdit();
        LocalDateTime maintenant = LocalDateTime.now(horloge);
        verifierEtat(lecon, maintenant);
        if (planning.modifications().stream().anyMatch(m -> m.leconId() == leconId && m.ouverte())) {
            throw ErreurApi.conflit("DEMANDE_EN_COURS", "Une demande est déjà ouverte pour cette leçon.", "id");
        }
        verifierCible(lecon, cibleId);
        long id = planning.demander(leconId, auteur, lecon.creneau().id(), cibleId, motif.strip());
        Modification demande = modification(id);
        if (direct && role == Role.ELEVE && !lecon.creneau().debut().isBefore(maintenant.plusHours(24))) {
            return appliquer(demande, lecon, "Report direct", null);
        }
        notifier(lecon, "Demande de modification " + id + " en attente de décision.");
        return demande;
    }

    @Transactional
    Modification decider(long secretaire, long id, Decision decision, String reponse, Long proposition) {
        planning.verrouiller();
        Modification demande = modification(id);
        if (demande.statut() != Decision.EN_ATTENTE) throw dejaTraitee();
        Lecon lecon = lecon(demande.leconId());
        if (decision == Decision.ACCEPTEE) {
            return appliquer(demande, lecon, reponse, secretaire);
        }
        long cible = demande.cibleId();
        if (decision == Decision.PROPOSEE) {
            verifierEtat(lecon, LocalDateTime.now(horloge));
            verifierCible(lecon, proposition);
            cible = proposition;
        }
        planning.decider(id, decision, cible, reponse, secretaire);
        notifier(lecon, "Demande " + id + " " + decision + " — " + reponse);
        return modification(id);
    }

    @Transactional
    Modification repondre(long auteur, long id, boolean accepter) {
        planning.verrouiller();
        Modification demande = modification(id);
        if (demande.auteurId() != auteur) throw ErreurApi.interdit();
        if (demande.statut() != Decision.PROPOSEE) throw dejaTraitee();
        Lecon lecon = lecon(demande.leconId());
        if (accepter) return appliquer(demande, lecon, demande.reponse(), demande.decideurId());
        planning.decider(id, Decision.REFUSEE, demande.cibleId(), "Proposition refusée par le demandeur", demande.decideurId());
        notifier(lecon, "Proposition refusée pour la demande " + id);
        return modification(id);
    }

    private Modification appliquer(Modification demande, Lecon lecon, String reponse, Long decideur) {
        verifierEtat(lecon, LocalDateTime.now(horloge));
        Creneau cible = verifierCible(lecon, demande.cibleId());
        int variation = lecon.creneau().dureeMinutes() - cible.dureeMinutes();
        planning.reporter(lecon.id(), cible.id());
        planning.retirer(lecon.eleveId(), cible.id());
        reservations.prevenirAttente(lecon);
        planning.tracer(decideur == null ? demande.auteurId() : decideur, "REPORT", lecon.id(),
                lecon.creneau().id() + " vers " + cible.id());
        if (variation != 0) {
            planning.mouvement(lecon.eleveId(), lecon.id(), "REPORT_" + demande.id(), variation);
        }
        planning.decider(demande.id(), Decision.ACCEPTEE, cible.id(), reponse, decideur);
        String message = "Leçon reportée au créneau " + cible.id() + " — " + reponse;
        notifier(lecon, message);
        if (cible.moniteurId() != lecon.creneau().moniteurId()) {
            planning.notifier(cible.moniteurId(), lecon.id(), message);
        }
        return modification(demande.id());
    }

    private void notifier(Lecon lecon, String message) {
        planning.notifier(lecon.eleveId(), lecon.id(), message);
        planning.notifier(lecon.creneau().moniteurId(), lecon.id(), message);
    }

    private Creneau verifierCible(Lecon lecon, long cibleId) {
        if (lecon.creneau().id() == cibleId) {
            throw ErreurApi.refus("CRENEAU_IDENTIQUE", "Choisissez un autre créneau.", "creneauId");
        }
        Creneau cible = planning.creneau(cibleId).orElseThrow(() -> ErreurApi.introuvable("creneauId"));
        reservations.verifierReport(lecon, cible);
        return cible;
    }

    private void verifierEtat(Lecon lecon, LocalDateTime maintenant) {
        if (lecon.statut() != Statut.CONFIRMEE || !maintenant.isBefore(lecon.creneau().debut())) {
            throw ErreurApi.conflit("REPORT_IMPOSSIBLE", "Seule une leçon confirmée à venir peut être déplacée.", "id");
        }
    }

    private ErreurApi dejaTraitee() {
        return ErreurApi.conflit("DECISION_INVALIDE", "Cette demande ne permet plus cette action.", "id");
    }

    private Lecon lecon(long id) {
        return planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    private Modification modification(long id) {
        return planning.modification(id).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    private boolean participant(Lecon lecon, long auteur, Role role) {
        return role == Role.ELEVE && lecon.eleveId() == auteur
                || role == Role.MONITEUR && lecon.creneau().moniteurId() == auteur;
    }

    @Transactional(readOnly = true)
    List<Modification> lister(long auteur, Role role) {
        return planning.modifications().stream()
                .filter(m -> role == Role.SECRETAIRE || m.auteurId() == auteur).toList();
    }

    Modification consulter(long auteur, Role role, long id) {
        Modification m = modification(id);
        if (role != Role.SECRETAIRE && m.auteurId() != auteur) throw ErreurApi.interdit();
        return m;
    }

    List<Notification> notifications(long id) { return planning.notifications(id); }
    List<Mouvement> mouvements(long id) { return planning.mouvements(id); }
}
