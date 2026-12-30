package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import ma.ensmr.edudrive.auth.Comptes;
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
class PlanningService {
    private final Planning planning;
    private final Comptes comptes;
    private final Clock horloge;

    PlanningService(Planning planning, Comptes comptes, Clock horloge, @Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.comptes = comptes;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    record VueLecon(long id, String type, LocalDateTime debut, int dureeMinutes, Statut statut,
                    long eleveId, String eleve, long moniteurId, String moniteur, long vehiculeId,
                    String lieu, LocalDateTime debutReel, LocalDateTime finReelle, Long dureeReelleMinutes) {}
    record Statistiques(long lecons, long confirmees, long enCours, long terminees, long annulees, long absences) {}

    private VueLecon vue(Lecon l) {
        Creneau c = l.creneau();
        Long duree = l.finReelle() == null ? null : Duration.between(l.debutReel(), l.finReelle()).toMinutes();
        return new VueLecon(l.id(), c.type(), c.debut(), c.dureeMinutes(), l.statut(),
                l.eleveId(), nom(l.eleveId()), c.moniteurId(), nom(c.moniteurId()),
                c.vehiculeId(), c.lieu(), l.debutReel(), l.finReelle(), duree);
    }

    private String nom(long id) {
        return comptes.parId(id).map(Compte::nom).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    @Transactional(readOnly = true)
    List<VueLecon> lister(long id, Compte.Role role, LocalDate date, Long moniteur, Long vehicule) {
        return planning.lecons().stream()
                .filter(l -> switch (role) {
                    case ELEVE -> l.eleveId() == id;
                    case MONITEUR -> l.creneau().moniteurId() == id;
                    case SECRETAIRE -> true;
                    case ADMINISTRATEUR -> false;
                })
                .filter(l -> date == null || date.equals(l.creneau().debut().toLocalDate()))
                .filter(l -> moniteur == null || moniteur == l.creneau().moniteurId())
                .filter(l -> vehicule == null || vehicule == l.creneau().vehiculeId())
                .map(this::vue).toList();
    }

    @Transactional
    VueLecon transition(long moniteur, long id, Statut cible) {
        planning.verrouiller();
        Lecon l = leconDuMoniteur(moniteur, id);
        LocalDateTime maintenant = LocalDateTime.now(horloge);
        LocalDateTime debut = l.debutReel();
        LocalDateTime fin = null;
        if (cible == Statut.TERMINEE && l.statut() == Statut.EN_COURS) {
            fin = maintenant;
        } else if ((cible == Statut.EN_COURS || cible == Statut.ABSENT) && l.statut() == Statut.CONFIRMEE) {
            if (maintenant.isBefore(l.creneau().debut())) {
                throw ErreurApi.refus("TROP_TOT", "La leçon n’a pas encore commencé.", "id");
            }
            if (cible == Statut.EN_COURS) debut = maintenant;
        } else {
            throw ErreurApi.conflit("TRANSITION_INVALIDE", "Cette action est incompatible avec le statut actuel.", "id");
        }
        planning.changerStatut(id, cible, debut, fin);
        return vue(planning.lecon(id).orElseThrow());
    }

    private Lecon leconDuMoniteur(long moniteur, long id) {
        Lecon l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (l.creneau().moniteurId() != moniteur) throw ErreurApi.interdit();
        return l;
    }

    @Transactional
    Evaluation evaluer(long moniteur, Evaluation e) {
        planning.verrouiller();
        Lecon l = leconDuMoniteur(moniteur, e.leconId());
        if (l.statut() != Statut.TERMINEE) {
            throw ErreurApi.conflit("LECON_NON_TERMINEE", "Terminez la leçon avant de l’évaluer.", "id");
        }
        planning.evaluer(e);
        return e;
    }

    @Transactional(readOnly = true)
    List<Evaluation> livret(long id, Compte.Role role, long eleve) {
        boolean autorise = role == Compte.Role.ELEVE && id == eleve
                || role == Compte.Role.MONITEUR && planning.lecons().stream()
                .anyMatch(l -> l.eleveId() == eleve && l.creneau().moniteurId() == id && l.statut() != Statut.ANNULEE);
        if (!autorise) throw ErreurApi.interdit();
        return planning.evaluations(eleve);
    }

    @Transactional(readOnly = true)
    Statistiques statistiques(LocalDate debut, LocalDate fin) {
        if (debut != null && fin != null && debut.isAfter(fin)) {
            throw ErreurApi.refus("PERIODE_INVALIDE", "Vérifiez la période.", "fin");
        }
        var lecons = planning.lecons().stream()
                .filter(l -> debut == null || !l.creneau().debut().toLocalDate().isBefore(debut))
                .filter(l -> fin == null || !l.creneau().debut().toLocalDate().isAfter(fin))
                .toList();
        return new Statistiques(lecons.size(), compter(lecons, Statut.CONFIRMEE), compter(lecons, Statut.EN_COURS),
                compter(lecons, Statut.TERMINEE), compter(lecons, Statut.ANNULEE), compter(lecons, Statut.ABSENT));
    }

    private long compter(List<Lecon> lecons, Statut statut) {
        return lecons.stream().filter(l -> l.statut() == statut).count();
    }

    List<Forfait> soldes(boolean epuises, LocalDate echeance) {
        return planning.forfaits().stream()
                .filter(f -> !epuises || f.soldeMinutes() <= 0)
                .filter(f -> echeance == null || !f.finValidite().isAfter(echeance)).toList();
    }
    List<Vehicule> vehicules() { return planning.vehiculesDisponibles(); }
}
