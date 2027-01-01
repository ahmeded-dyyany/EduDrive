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
import ma.ensmr.edudrive.auth.Comptes;
import ma.ensmr.edudrive.auth.Compte;

import static ma.ensmr.edudrive.planning.Planning.*;

@Service
@Profile("p1")
class ReservationService {
    private final Planning planning;
    private final Clock horloge;
    private final int delaiJours;
    private final Comptes comptes;

    ReservationService(Planning planning, Comptes comptes, Clock horloge, @Value("${edudrive.zone}") String zone,
                       @Value("${edudrive.delai-jours}") int delaiJours) {
        this.planning = planning;
        this.comptes = comptes;
        this.horloge = horloge.withZone(ZoneId.of(zone));
        this.delaiJours = delaiJours;
    }

    record Confirmation(long id, Statut statut, int dureeMinutes, int soldeMinutes) {}
    record Resultat(Confirmation confirmation, boolean nouvelle) {}
    record Annulation(long id, Statut statut, int remboursementMinutes, int soldeMinutes) {}

    @Transactional(readOnly = true)
    List<Creneau> disponibles(long eleve, LocalDate date, Long moniteurId, String type, Integer dureeMinutes) {
        var plages = planning.plages();
        if (dureeMinutes != null && !List.of(30,60,90).contains(dureeMinutes)) {
            throw ErreurApi.refus("DUREE_INVALIDE", "Choisissez 30, 60 ou 90 minutes.", "dureeMinutes");
        }
        LocalDateTime minimum = LocalDateTime.now(horloge).plusDays(planning.delaiReservation(delaiJours));
        return planning.offres(eleve, minimum, date, moniteurId, type, dureeMinutes).stream()
                .filter(c -> moniteurDisponible(c, plages))
                .toList();
    }

    record Offre(long id, LocalDateTime debut, int dureeMinutes, String type, long moniteurId,
                 String moniteur, long vehiculeId, String lieu, boolean disponible) {}

    List<Offre> offres(long eleve, LocalDate date, Long moniteurId, String type, Integer dureeMinutes) {
        var noms = new java.util.HashMap<Long, String>();
        return disponibles(eleve, date, moniteurId, type, dureeMinutes).stream().map(c -> {
            String nom = noms.computeIfAbsent(c.moniteurId(), id -> comptes.parId(id).orElseThrow().nom());
            return new Offre(c.id(), c.debut(), c.dureeMinutes(), c.type(), c.moniteurId(), nom,
                    c.vehiculeId(), c.lieu(), c.disponible());
        }).toList();
    }

    record Suggestion(Creneau creneau, int score, List<String> raisons) {}

    @Transactional(readOnly = true)
    List<Suggestion> suggerer(long eleve, Long referent, String lieu) {
        Long prefere = referent == null ? planning.referent(eleve).orElse(null) : referent;
        var proches = planning.proches(lieu);
        var historique = planning.lecons().stream().filter(l -> l.eleveId() == eleve
                && l.statut() != Statut.ANNULEE && l.statut() != Statut.ABSENT).map(Lecon::creneau).toList();
        var f = forfait(eleve);
        return disponibles(eleve,null,null,null,null).stream()
                .filter(c -> c.dureeMinutes() <= f.soldeMinutes() && !c.debut().toLocalDate().isAfter(f.finValidite()))
                .map(c -> {
                    var raisons = new java.util.ArrayList<String>();
                    if (prefere != null && prefere == c.moniteurId()) raisons.add("MONITEUR_PREFERE");
                    if (c.lieu().equalsIgnoreCase(lieu)) raisons.add("LIEU_PREFERE");
                    else if (proches.contains(c.lieu())) raisons.add("LIEU_PROCHE");
                    if (historique.stream().anyMatch(h -> h.debut().getDayOfWeek() == c.debut().getDayOfWeek()
                            && h.debut().getHour() == c.debut().getHour())) raisons.add("HORAIRE_HABITUEL");
                    if (historique.stream().anyMatch(h -> h.fin().isBefore(c.debut())
                            && !h.fin().plusDays(7).isBefore(c.debut()))) raisons.add("CONTINUITE");
                    return new Suggestion(c,raisons.size(),raisons);
                }).sorted(java.util.Comparator.comparingInt(Suggestion::score).reversed()
                        .thenComparing(s -> s.creneau().debut())).limit(10).toList();
    }

    @Transactional
    Resultat reserver(long eleve, ReservationController.Demande demande) {
        planning.verrouillerReservation(eleve, demande.creneauId());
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
        planning.retirer(eleve, c.id());
        planning.cloreFlash(c.id());
        planning.tracer(eleve, "RESERVATION", id, "Créneau " + c.id());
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

    boolean moniteurDisponible(Creneau c, List<Plage> plages) {
        if (comptes.parId(c.moniteurId()).filter(m -> m.actif() && m.role() == Compte.Role.MONITEUR).isEmpty()) return false;
        boolean horairesDefinis = false;
        boolean couvert = false;
        for (var p : plages) {
            if (p.moniteurId() != c.moniteurId() || p.statut() != Decision.ACCEPTEE) continue;
            if (!p.disponible()) {
                if (c.debut().isBefore(p.fin()) && p.debut().isBefore(c.fin())) return false;
            } else if (p.debut().toLocalDate().equals(c.debut().toLocalDate())) {
                horairesDefinis = true;
                if (!c.debut().isBefore(p.debut()) && !c.fin().isAfter(p.fin())) couvert = true;
            }
        }
        return !horairesDefinis || couvert;
    }

    int calculerSolde(long eleve, Creneau c, Lecon initiale) {
        return calculerSolde(eleve, c, initiale, false);
    }

    void verifierRemplacement(Lecon l, Creneau cible) {
        if (!l.creneau().debut().equals(cible.debut()) || l.creneau().dureeMinutes() != cible.dureeMinutes()) {
            throw ErreurApi.refus("HORAIRE_MODIFIE", "Utilisez une demande de report.", "creneauId");
        }
        calculerSolde(l.eleveId(), cible, l, true);
    }

    private int calculerSolde(long eleve, Creneau c, Lecon initiale, boolean remplacement) {
        int delai = planning.delaiReservation(delaiJours);
        var maintenant = LocalDateTime.now(horloge);
        if (!remplacement && c.debut().isBefore(maintenant.plusDays(delai))
                && (initiale != null || !c.debut().isAfter(maintenant) || !planning.flash(eleve,c.id()))) {
            throw ErreurApi.refus("DELAI_INSUFFISANT", "Réservez au moins " + delai + " jours à l’avance.", "creneauId");
        }
        if (!c.disponible()) {
            throw ErreurApi.conflit("VEHICULE_INDISPONIBLE", "Ce véhicule est indisponible.", "vehiculeId");
        }
        if (!moniteurDisponible(c, planning.plages())) {
            throw ErreurApi.conflit("MONITEUR_INDISPONIBLE", "Le moniteur est indisponible.", "moniteurId");
        }
        if (!planning.compatible(eleve, c)) {
            throw ErreurApi.refus("PERMIS_INCOMPATIBLE", "Vérifiez la catégorie, la boîte et l’habilitation du moniteur.", "creneauId");
        }
        ErreurApi conflit = planning.conflit(c, eleve, initiale == null ? null : initiale.id());
        if (conflit != null) throw conflit;

        Forfait forfait = forfait(eleve);
        if (c.debut().toLocalDate().isAfter(forfait.finValidite())) {
            throw ErreurApi.refus("FORFAIT_EXPIRE", "Le forfait ne couvre pas la date de la leçon.", null);
        }
        int credit = initiale == null ? 0 : initiale.creneau().dureeMinutes();
        return forfait.soldeMinutes() + credit - c.dureeMinutes();
    }

    // Intervalles [début, fin). Une séance peut commencer exactement à la fin de la précédente.
    static ErreurApi conflit(Creneau c, long eleve, List<Lecon> lecons, boolean circuitExclusif) {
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
            if (circuitExclusif && c.lieu().equalsIgnoreCase(autre.lieu()) && c.lieu().startsWith("Circuit ")) {
                return ErreurApi.conflit("LIEU_OCCUPE", "Ce circuit est déjà réservé.", "lieu");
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
        planning.tracer(auteur, "ANNULATION", id, message + " / crédit " + remboursement);
        prevenirAttente(l);
        return new Annulation(id, Statut.ANNULEE, remboursement, forfait(eleve).soldeMinutes());
    }

    @Transactional(readOnly = true)
    Annulation apercu(long eleve, long id) {
        Lecon l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (l.eleveId() != eleve) throw ErreurApi.interdit();
        var maintenant = LocalDateTime.now(horloge);
        if (l.statut() != Statut.CONFIRMEE || !maintenant.isBefore(l.creneau().debut())) {
            throw ErreurApi.conflit("ANNULATION_IMPOSSIBLE", "La leçon ne peut plus être annulée.", "id");
        }
        int credit = remboursement(maintenant, l.creneau());
        return new Annulation(id, l.statut(), credit, forfait(eleve).soldeMinutes() + credit);
    }

    @Transactional
    int rejoindre(long eleve, long id) {
        planning.verrouiller();
        var c = planning.creneau(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        var f = forfait(eleve);
        if (!c.debut().isAfter(LocalDateTime.now(horloge)) || !c.disponible()
                || f.finValidite().isBefore(c.debut().toLocalDate()) || f.soldeMinutes() < c.dureeMinutes()) {
            throw ErreurApi.refus("ATTENTE_IMPOSSIBLE", "Vérifiez la date, le véhicule et le forfait.", "id");
        }
        if (planning.lecons().stream().noneMatch(l -> l.creneau().id() == id && l.statut() == Statut.CONFIRMEE
                && l.eleveId() != eleve)) {
            throw ErreurApi.refus("CRENEAU_NON_COMPLET", "Seul un créneau déjà pris permet cette inscription.", "id");
        }
        var file = planning.attente(id);
        for (int i = 0; i < file.size(); i++) if (file.get(i).eleveId() == eleve) return i + 1;
        planning.rejoindre(eleve, id);
        return file.size() + 1;
    }

    void prevenirAttente(Lecon ancienne) {
        var c = ancienne.creneau();
        var urgences = new java.util.HashMap<Long, LocalDateTime>();
        var maintenant = LocalDateTime.now(horloge);
        for (var e : planning.examens()) {
            if (!e.debut().isAfter(maintenant)) continue;
            planning.candidats().stream().filter(a -> a.examenId()==e.id() && a.resultat().equals("INSCRIT"))
                    .forEach(a -> urgences.put(a.eleveId(),e.debut()));
        }
        var file = planning.attente(c.id()).stream()
                .sorted(java.util.Comparator.comparing((Attente a) -> urgences.getOrDefault(a.eleveId(),LocalDateTime.MAX))
                        .thenComparingLong(Attente::id)).toList();
        for (var a : file) {
            var f = forfait(a.eleveId());
            if (f.soldeMinutes() >= c.dureeMinutes() && !f.finValidite().isBefore(c.debut().toLocalDate())
                    && c.disponible() && moniteurDisponible(c, planning.plages())
                    && planning.compatible(a.eleveId(), c) && planning.conflit(c, a.eleveId(), null) == null) {
                String suite = "Vérifiez la disponibilité avant de réserver.";
                if (c.debut().isAfter(maintenant) && c.debut().isBefore(maintenant.plusDays(planning.delaiReservation(delaiJours)))) {
                    planning.inviter(a.eleveId(), c.id());
                    suite = planning.flash(a.eleveId(), c.id())
                            ? "Offre flash de 10 minutes maximum, avant le départ. Première confirmation retenue."
                            : "Contactez le secrétariat, délai de réservation dépassé.";
                }
                planning.notifier(a.eleveId(), ancienne.id(), "Créneau " + c.id() + " libéré. " + suite);
            }
            planning.retirer(a.eleveId(), c.id());
        }
    }

    static int remboursement(LocalDateTime maintenant, Creneau c) {
        return Duration.between(maintenant, c.debut()).compareTo(Duration.ofHours(24)) >= 0 ? c.dureeMinutes() : 0;
    }
}
