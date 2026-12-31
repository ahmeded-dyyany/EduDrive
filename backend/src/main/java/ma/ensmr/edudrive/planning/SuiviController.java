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
class SuiviController {
    private final Planning planning;
    private final PlanningService service;
    private final Clock horloge;

    SuiviController(Planning planning, PlanningService service, Clock horloge, @Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.service = service;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    record QR(String code, LocalDateTime expiration) {}
    record Scan(@NotBlank @Size(max=40) String code) {}
    record Avis(@NotNull @Min(1) @Max(5) Integer seance, @NotNull @Min(1) @Max(5) Integer moniteur,
                @Size(max=1000) String commentaire) {}
    record Bilan(long leconId, LocalDateTime debut, String type, Statut statut, long moniteurId,
                 long vehiculeId, int dureeMinutes, List<Evaluation> evaluations) {}
    record Progression(String competence, int niveau, boolean difficulteRecurrente, List<Evaluation> historique) {}

    private Lecon lecon(long id) {
        return planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @PostMapping("/lecons/{id}/qr")
    @Transactional
    QR generer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        planning.verrouiller();
        var l = lecon(id);
        if (l.eleveId() != acteur(jwt)) throw ErreurApi.interdit();
        if (l.statut() != Statut.EN_COURS) throw ErreurApi.conflit("HORS_SEANCE", "Démarrez la leçon.", "id");
        var qr = new QR(UUID.randomUUID().toString(), LocalDateTime.now(horloge).plusMinutes(2));
        planning.produireCode(id,qr.code(),qr.expiration());
        return qr;
    }

    @PostMapping("/lecons/{id}/presence")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void pointer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Scan scan) {
        planning.verrouiller();
        var l = lecon(id);
        if (l.creneau().moniteurId() != acteur(jwt)) throw ErreurApi.interdit();
        if (l.statut() != Statut.EN_COURS || !planning.pointer(id,scan.code(),LocalDateTime.now(horloge))) {
            throw ErreurApi.conflit("QR_INVALIDE", "Code invalide, expiré ou déjà utilisé.", "code");
        }
        planning.tracer(acteur(jwt),"PRESENCE",id,"QR confirmé");
    }

    @PostMapping("/lecons/{id}/avis")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Avis noter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Avis avis) {
        planning.verrouiller();
        var l = lecon(id);
        if (l.eleveId() != acteur(jwt)) throw ErreurApi.interdit();
        if (l.statut() != Statut.TERMINEE) throw ErreurApi.conflit("LECON_NON_TERMINEE","Attendez la fin de la séance.","id");
        planning.noter(id,avis.seance(),avis.moniteur(),avis.commentaire());
        return avis;
    }

    @GetMapping("/moi/historique")
    @Transactional(readOnly=true)
    List<Bilan> historique(@AuthenticationPrincipal Jwt jwt) {
        long eleve = acteur(jwt);
        var notes = planning.evaluations(eleve).stream().collect(java.util.stream.Collectors.groupingBy(Evaluation::leconId));
        return planning.lecons().stream().filter(l -> l.eleveId() == eleve)
                .filter(l -> l.statut() == Statut.TERMINEE || l.statut() == Statut.ABSENT)
                .map(l -> new Bilan(l.id(),l.creneau().debut(),l.creneau().type(),l.statut(),l.creneau().moniteurId(),
                        l.creneau().vehiculeId(),l.creneau().dureeMinutes(),notes.getOrDefault(l.id(),List.of())))
                .toList();
    }

    @GetMapping("/eleves/{id}/progression")
    @Transactional
    List<Progression> progression(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        var notes = service.livret(acteur(jwt), Compte.Role.valueOf(jwt.getClaimAsString("role")),id);
        var groupes = new TreeMap<String,List<Evaluation>>(String.CASE_INSENSITIVE_ORDER);
        notes.forEach(e -> groupes.computeIfAbsent(e.competence(), cle -> new ArrayList<>()).add(e));
        return groupes.entrySet().stream().map(entree -> {
            var historique = entree.getValue();
            var niveaux = historique.stream().map(Evaluation::niveau).filter(n -> n > 0).toList();
            int niveau = niveaux.isEmpty() ? 0 : niveaux.getLast();
            boolean faible = niveaux.size() >= 2 && niveau <= 2 && niveaux.get(niveaux.size()-2) <= 2;
            return new Progression(entree.getKey(), niveau, faible, historique);
        }).toList();
    }
}
