package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

import static ma.ensmr.edudrive.planning.Planning.*;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class RessourcesController {
    private final Planning planning;
    private final EntretienService entretien;
    private final ReservationService reservations;
    private final Clock horloge;
    private final String valideur;

    RessourcesController(Planning planning, ReservationService reservations, Clock horloge, EntretienService entretien,
                         @Value("${edudrive.zone}") String zone,
                         @Value("${edudrive.valideur-plages:}") String valideur) {
        this.planning = planning;
        this.entretien = entretien;
        this.reservations = reservations;
        this.horloge = horloge.withZone(ZoneId.of(zone));
        this.valideur = valideur;
    }

    record Ouverture(@NotNull LocalDateTime debut, @Positive int dureeMinutes,
                     @NotBlank @Size(max=50) String type, @Positive long moniteurId,
                     @Positive long vehiculeId, @NotBlank @Size(max=100) String lieu) {}
    record Horaire(@NotNull LocalDateTime debut, @NotNull LocalDateTime fin,
                   @NotNull Boolean disponible, @NotBlank @Size(max=250) String motif) {}
    record Traitement(@NotNull Boolean accepter) {}
    record Impact(Plage plage, List<Long> lecons) {}
    record Affectation(@Positive long initialId, @Positive long creneauId, @NotBlank @Size(max=200) String motif) {}
    enum Etat { DISPONIBLE, MAINTENANCE, HORS_SERVICE }
    record Changement(@NotNull Etat etat, @NotBlank @Size(max=200) String motif) {}

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @PostMapping("/creneaux")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    Creneau publier(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Ouverture d,
                    @RequestParam(required=false) Long remplacementDe) {
        planning.verrouiller();
        var c = new Creneau(0, d.debut(), d.dureeMinutes(), d.type().strip(), d.moniteurId(),
                d.vehiculeId(), d.lieu().strip(), true);
        if (!List.of(30,60,90).contains(c.dureeMinutes()) || !c.debut().isAfter(LocalDateTime.now(horloge))
                || !c.debut().toLocalDate().equals(c.fin().toLocalDate())) {
            throw ErreurApi.refus("HORAIRE_INVALIDE", "Choisissez une plage future de 30, 60 ou 90 minutes.", "debut");
        }
        if (!reservations.moniteurDisponible(c, planning.plages())
                || planning.vehiculesDisponibles().stream().noneMatch(v -> v.id() == c.vehiculeId())) {
            throw ErreurApi.conflit("RESSOURCE_INDISPONIBLE", "Vérifiez le moniteur et le véhicule.", null);
        }
        Lecon initiale = remplacementDe == null ? null : aDeplacer(remplacementDe);
        if (initiale != null && !compatible(initiale.creneau(), c)) {
            throw ErreurApi.refus("REMPLACEMENT_INCOMPATIBLE", "Conservez les paramètres de la leçon.", "remplacementDe");
        }
        var autres = planning.lecons().stream().filter(l -> initiale == null || l.id()!=initiale.id()).toList();
        var conflit = reservations.conflit(c, initiale == null ? -1 : initiale.eleveId(), autres);
        if (conflit != null) throw conflit;
        if (planning.creneaux().stream().anyMatch(p -> p.debut().equals(c.debut()) && p.moniteurId() == c.moniteurId()
                && p.vehiculeId() == c.vehiculeId() && p.dureeMinutes() == c.dureeMinutes()
                && p.lieu().equalsIgnoreCase(c.lieu()) && p.type().equalsIgnoreCase(c.type()))) {
            throw ErreurApi.conflit("CRENEAU_EXISTANT", "Ce créneau est déjà publié.", "debut");
        }
        long id = planning.publier(c);
        planning.tracer(acteur(jwt), "PUBLICATION", id, c.type());
        return planning.creneau(id).orElseThrow();
    }

    @PostMapping("/plages")
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    Impact soumettre(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Horaire d) {
        planning.verrouiller();
        if (!d.debut().isBefore(d.fin()) || !d.fin().isAfter(LocalDateTime.now(horloge))
                || (d.disponible() && !d.debut().toLocalDate().equals(d.fin().toLocalDate()))) {
            throw ErreurApi.refus("PLAGE_INVALIDE", "Vérifiez les dates de la plage.", "fin");
        }
        var plage = new Plage(0, acteur(jwt), d.debut(), d.fin(), d.disponible(), d.motif().strip(), Decision.EN_ATTENTE, null);
        long id = planning.soumettre(plage);
        planning.tracer(acteur(jwt), "DEMANDE_PLAGE", id, d.disponible() ? "Disponibilité" : "Indisponibilité");
        return impact(plage(id));
    }

    private Plage plage(long id) {
        return planning.plages().stream().filter(p -> p.id() == id).findFirst().orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    private Impact impact(Plage p) {
        var plages = new ArrayList<>(planning.plages());
        if (p.statut() == Decision.EN_ATTENTE) {
            plages.add(new Plage(p.id(),p.moniteurId(),p.debut(),p.fin(),p.disponible(),p.motif(),Decision.ACCEPTEE,null));
        }
        return new Impact(p, planning.lecons().stream().filter(l -> l.statut() == Statut.CONFIRMEE)
                .filter(l -> l.creneau().moniteurId() == p.moniteurId())
                .filter(l -> p.disponible() ? p.debut().toLocalDate().equals(l.creneau().debut().toLocalDate())
                        : l.creneau().debut().isBefore(p.fin()) && l.creneau().fin().isAfter(p.debut()))
                .filter(l -> !reservations.moniteurDisponible(l.creneau(), plages)).map(Lecon::id).toList());
    }

    @GetMapping("/plages")
    List<Impact> plages(@AuthenticationPrincipal Jwt jwt) {
        return planning.plages().stream()
                .filter(p -> p.moniteurId() == acteur(jwt) || valideur.equals(jwt.getClaimAsString("role")))
                .map(this::impact).toList();
    }

    @PostMapping("/plages/{id}/decision")
    @Transactional
    Impact arbitrer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Traitement d) {
        if (!valideur.equals(jwt.getClaimAsString("role"))) throw ErreurApi.interdit();
        planning.verrouiller();
        var p = plage(id);
        if (p.statut() != Decision.EN_ATTENTE || !p.fin().isAfter(LocalDateTime.now(horloge))) {
            throw ErreurApi.conflit("PLAGE_CLOTUREE", "Cette plage est clôturée.", "id");
        }
        Decision decision = d.accepter() ? Decision.ACCEPTEE : Decision.REFUSEE;
        planning.arbitrer(id, decision, acteur(jwt));
        planning.tracer(acteur(jwt), "DECISION_PLAGE", id, decision.name());
        var resultat = impact(plage(id));
        if (d.accepter()) {
            for (long lecon : resultat.lecons()) {
                planning.notifier(p.moniteurId(), lecon, "Indisponibilité validée, leçon à réaffecter.");
            }
        }
        return resultat;
    }

    @GetMapping("/vehicules")
    List<Vehicule> vehicules() { return planning.parc(); }

    private Vehicule vehicule(long id) {
        return planning.parc().stream().filter(v -> v.id() == id).findFirst()
                .orElseThrow(() -> ErreurApi.introuvable("vehiculeId"));
    }

    @PostMapping("/vehicules/{id}/etat")
    @Transactional
    List<Long> etat(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Changement d) {
        planning.verrouiller();
        var v = vehicule(id);
        if (jwt.getClaimAsString("role").equals("MONITEUR") && (d.etat() != Etat.HORS_SERVICE
                || planning.lecons().stream().noneMatch(l -> l.creneau().vehiculeId() == id
                && l.creneau().moniteurId() == acteur(jwt) && l.statut() != Statut.ANNULEE))) throw ErreurApi.interdit();
        boolean change = !v.etat().equals(d.etat().name());
        if (d.etat()==Etat.DISPONIBLE) {
            if (entretien.depasse(id)) throw ErreurApi.conflit("ENTRETIEN_REQUIS","Mettez à jour les échéances.","id");
            entretien.remiseEnService(id);
        }
        planning.etatVehicule(id,d.etat().name());
        if (change) planning.tracer(acteur(jwt), "VEHICULE", id, d.etat() + " " + d.motif());
        if (d.etat() == Etat.DISPONIBLE) return List.of();
        var touchees = planning.lecons().stream().filter(l -> l.creneau().vehiculeId() == id
                && l.statut() == Statut.CONFIRMEE && l.creneau().debut().isAfter(LocalDateTime.now(horloge))).toList();
        if (change) for (Lecon l : touchees) {
            planning.notifier(l.creneau().moniteurId(), l.id(), "Véhicule indisponible, remplacement nécessaire.");
            planning.notifier(l.eleveId(), l.id(), "Le secrétariat doit réaffecter votre véhicule.");
        }
        return touchees.stream().map(Lecon::id).toList();
    }

    private Lecon aDeplacer(long id) {
        var l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (l.statut() != Statut.CONFIRMEE || !l.creneau().debut().isAfter(LocalDateTime.now(horloge))) {
            throw ErreurApi.conflit("LECON_CLOTUREE", "Choisissez une leçon future confirmée.", "id");
        }
        return l;
    }

    private boolean compatible(Creneau c, Creneau autre) {
        var avant = vehicule(c.vehiculeId());
        var apres = vehicule(autre.vehiculeId());
        return memeSeance(c, autre) && avant.categorie().equals(apres.categorie()) && avant.boite().equals(apres.boite());
    }

    private boolean memeSeance(Creneau c, Creneau autre) {
        return c.id() != autre.id() && c.debut().equals(autre.debut()) && c.dureeMinutes() == autre.dureeMinutes()
                && c.type().equalsIgnoreCase(autre.type()) && c.lieu().equalsIgnoreCase(autre.lieu());
    }

    @GetMapping("/lecons/{id}/remplacements")
    List<Creneau> remplacements(@PathVariable long id) {
        var l = aDeplacer(id);
        var autres = planning.lecons().stream().filter(a -> a.id() != id).toList();
        var plages = planning.plages();
        var parc = planning.parc();
        var avant = vehicule(l.creneau().vehiculeId());
        var compatibles = parc.stream().filter(v -> avant.categorie().equals(v.categorie())
                && avant.boite().equals(v.boite())).map(Vehicule::id).collect(java.util.stream.Collectors.toSet());
        return planning.creneaux().stream().filter(Creneau::disponible)
                .filter(c -> memeSeance(l.creneau(), c) && compatibles.contains(c.vehiculeId()))
                .filter(c -> reservations.moniteurDisponible(c, plages))
                .filter(c -> reservations.conflit(c, l.eleveId(), autres) == null).toList();
    }

    @PostMapping("/lecons/{id}/reaffectation")
    @Transactional
    Creneau reaffecter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Affectation d) {
        planning.verrouiller();
        var l = aDeplacer(id);
        var c = planning.creneau(d.creneauId()).orElseThrow(() -> ErreurApi.introuvable("creneauId"));
        if (l.creneau().id() != d.initialId() || !compatible(l.creneau(),c)
                || planning.modifications().stream().anyMatch(m -> m.leconId() == id && m.ouverte())) {
            throw ErreurApi.conflit("AFFECTATION_INCOMPATIBLE", "Actualisez la leçon et vérifiez les ressources.", "creneauId");
        }
        reservations.verifierRemplacement(l, c);
        planning.reporter(id,c.id());
        planning.tracer(acteur(jwt),"REAFFECTATION",id,d.initialId() + " vers " + c.id() + " " + d.motif());
        var destinataires = new HashSet<>(List.of(l.eleveId(),l.creneau().moniteurId(),c.moniteurId()));
        destinataires.forEach(a -> planning.notifier(a,id,"Leçon réaffectée au créneau " + c.id()));
        return c;
    }

    @GetMapping("/journal")
    List<Journal> journal(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="50") int taille) {
        if (page < 0 || taille < 1 || taille > 100) throw ErreurApi.refus("PAGE_INVALIDE", "Taille de 1 à 100.", "taille");
        return planning.journal(page, taille);
    }
}
