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
    private final ReservationService reservations;

    PlanningService(Planning planning, Comptes comptes, ReservationService reservations, Clock horloge, @Value("${edudrive.zone}") String zone) {
        this.reservations = reservations;
        this.planning = planning;
        this.comptes = comptes;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    record VueLecon(long id, String type, LocalDateTime debut, int dureeMinutes, Statut statut,
                    long eleveId, String eleve, long moniteurId, String moniteur, long vehiculeId,
                    String lieu, LocalDateTime debutReel, LocalDateTime finReelle, Long dureeReelleMinutes, long revision) {}
    record Statistiques(long lecons, long confirmees, long enCours, long terminees, long annulees, long absences,
                        long minutesPlanifiees, long minutesRealisees, java.util.Map<String,Long> parJourHeure) {}

    private VueLecon vue(Lecon l) {
        Creneau c = l.creneau();
        Long duree = l.finReelle() == null ? null : Duration.between(l.debutReel(), l.finReelle()).toMinutes();
        return new VueLecon(l.id(), c.type(), c.debut(), c.dureeMinutes(), l.statut(),
                l.eleveId(), nom(l.eleveId()), c.moniteurId(), nom(c.moniteurId()),
                c.vehiculeId(), c.lieu(), l.debutReel(), l.finReelle(), duree, l.revision());
    }

    private String nom(long id) {
        return comptes.parId(id).map(Compte::nom).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    @Transactional(readOnly = true)
    List<VueLecon> lister(long id, Compte.Role role, LocalDate date, Long moniteur, Long vehicule,
                          LocalDate debut, LocalDate fin, Statut statut, Long eleve, String lieu) {
        if (debut != null && fin != null && debut.isAfter(fin)) {
            throw ErreurApi.refus("PERIODE_INVALIDE", "Vérifiez la période.", "fin");
        }
        return planning.lecons().stream()
                .filter(l -> switch (role) {
                    case ELEVE -> l.eleveId() == id;
                    case MONITEUR -> l.creneau().moniteurId() == id;
                    case SECRETAIRE -> true;
                    case ADMINISTRATEUR -> false;
                })
                .filter(l -> date == null || date.equals(l.creneau().debut().toLocalDate()))
                .filter(l -> debut == null || !l.creneau().debut().toLocalDate().isBefore(debut))
                .filter(l -> fin == null || !l.creneau().debut().toLocalDate().isAfter(fin))
                .filter(l -> statut == null || statut == l.statut())
                .filter(l -> eleve == null || eleve == l.eleveId())
                .filter(l -> lieu == null || lieu.equalsIgnoreCase(l.creneau().lieu()))
                .filter(l -> moniteur == null || moniteur == l.creneau().moniteurId())
                .filter(l -> vehicule == null || vehicule == l.creneau().vehiculeId())
                .map(this::vue).toList();
    }

    @Transactional
    VueLecon transition(long moniteur, long id, Statut cible) {
        return transitionDatee(moniteur,id,cible,null);
    }

    @Transactional
    VueLecon transitionDatee(long moniteur, long id, Statut cible, LocalDateTime dateLocale) {
        planning.verrouiller();
        Lecon l = leconDuMoniteur(moniteur, id);
        LocalDateTime maintenant = LocalDateTime.now(horloge);
        if (dateLocale != null) {
            if (dateLocale.isAfter(maintenant) || dateLocale.isBefore(l.creneau().debut())
                    || l.debutReel()!=null && dateLocale.isBefore(l.debutReel())) {
                throw ErreurApi.refus("DATE_INVALIDE","Vérifiez l’heure de la saisie hors ligne.","dateLocale");
            }
            maintenant = dateLocale;
        }
        LocalDateTime debut = l.debutReel();
        LocalDateTime fin = null;
        if (cible == Statut.TERMINEE && l.statut() == Statut.EN_COURS) {
            fin = maintenant;
        } else if ((cible == Statut.EN_COURS || cible == Statut.ABSENT) && l.statut() == Statut.CONFIRMEE) {
            if (maintenant.isBefore(l.creneau().debut())) {
                throw ErreurApi.refus("TROP_TOT", "La leçon n’a pas encore commencé.", "id");
            }
            if (cible == Statut.EN_COURS) {
                if (!reservations.moniteurDisponible(l.creneau(),planning.plages())) {
                    throw ErreurApi.conflit("MONITEUR_INDISPONIBLE", "Réaffectez la leçon avant le départ.", "moniteurId");
                }
                if (!l.creneau().disponible()) {
                    throw ErreurApi.conflit("VEHICULE_INDISPONIBLE", "Remplacez le véhicule avant le départ.", "vehiculeId");
                }
                if (planning.lecons().stream().anyMatch(a -> a.statut() == Statut.EN_COURS
                        && (a.eleveId() == l.eleveId() || a.creneau().moniteurId() == moniteur
                        || a.creneau().vehiculeId() == l.creneau().vehiculeId()))) {
                    throw ErreurApi.conflit("SEANCE_EN_COURS", "Une séance utilise encore ces ressources.", "id");
                }
                debut = maintenant;
            }
        } else {
            throw ErreurApi.conflit("TRANSITION_INVALIDE", "Cette action est incompatible avec le statut actuel.", "id");
        }
        planning.changerStatut(id, cible, debut, fin);
        planning.tracer(moniteur, cible.name(), id, "Transition depuis " + l.statut());
        return vue(planning.lecon(id).orElseThrow());
    }

    Lecon leconDuMoniteur(long moniteur, long id) {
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
        planning.notifier(l.eleveId(), l.id(), "Livret actualisé : " + e.competence());
        return e;
    }

    @Transactional
    List<Evaluation> livret(long id, Compte.Role role, long eleve) {
        boolean autorise = role == Compte.Role.ELEVE && id == eleve
                || role == Compte.Role.MONITEUR && planning.lecons().stream()
                .anyMatch(l -> l.eleveId() == eleve && l.creneau().moniteurId() == id && l.statut() != Statut.ANNULEE);
        if (!autorise) throw ErreurApi.interdit();
        planning.tracer(id, "LECTURE_LIVRET", eleve, role.name());
        return planning.evaluations(eleve);
    }

    @Transactional(readOnly = true)
    Statistiques statistiques(LocalDate debut, LocalDate fin) {
        return statistiques(periode(debut,fin));
    }

    List<Lecon> periode(LocalDate debut, LocalDate fin) {
        if (debut != null && fin != null && debut.isAfter(fin)) {
            throw ErreurApi.refus("PERIODE_INVALIDE", "Vérifiez la période.", "fin");
        }
        return planning.lecons().stream()
                .filter(l -> debut == null || !l.creneau().debut().toLocalDate().isBefore(debut))
                .filter(l -> fin == null || !l.creneau().debut().toLocalDate().isAfter(fin))
                .toList();
    }

    private Statistiques statistiques(List<Lecon> lecons) {
        return new Statistiques(lecons.size(), compter(lecons, Statut.CONFIRMEE), compter(lecons, Statut.EN_COURS),
                compter(lecons, Statut.TERMINEE), compter(lecons, Statut.ANNULEE), compter(lecons, Statut.ABSENT),
                lecons.stream().filter(l -> l.statut() != Statut.ANNULEE).mapToLong(l -> l.creneau().dureeMinutes()).sum(),
                lecons.stream().filter(l -> l.finReelle() != null)
                        .mapToLong(l -> Duration.between(l.debutReel(), l.finReelle()).toMinutes()).sum(),
                lecons.stream().collect(java.util.stream.Collectors.groupingBy(l -> l.creneau().debut().getDayOfWeek()
                        + " " + l.creneau().debut().getHour(), java.util.TreeMap::new, java.util.stream.Collectors.counting())));
    }

    private long compter(List<Lecon> lecons, Statut statut) {
        return lecons.stream().filter(l -> l.statut() == statut).count();
    }

    List<Forfait> soldes(boolean epuises, LocalDate echeance) {
        return planning.forfaits().stream()
                .filter(f -> !epuises || f.soldeMinutes() <= 0)
                .filter(f -> echeance == null || !f.finValidite().isAfter(echeance)).toList();
    }
    List<Vehicule> vehicules(String categorie, String boite, LocalDateTime debut, Integer duree) {
        if ((debut == null) != (duree == null) || duree != null && !List.of(30,60,90).contains(duree)) {
            throw ErreurApi.refus("PLAGE_INVALIDE", "Précisez le début et la durée de 30, 60 ou 90 minutes.", "dureeMinutes");
        }
        var lecons = planning.lecons();
        return planning.vehiculesDisponibles().stream()
                .filter(v -> categorie == null || v.categorie().equalsIgnoreCase(categorie))
                .filter(v -> boite == null || v.boite().equalsIgnoreCase(boite))
                .filter(v -> debut == null || lecons.stream().noneMatch(l -> l.statut() != Statut.ANNULEE
                        && l.creneau().vehiculeId() == v.id() && debut.isBefore(l.creneau().fin())
                        && l.creneau().debut().isBefore(debut.plusMinutes(duree)))).toList();
    }
}
