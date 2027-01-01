package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.auth.Compte;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class PlanningController {
    private final PlanningService service;

    PlanningController(PlanningService service) {
        this.service = service;
    }

    private long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    private Compte.Role role(Jwt jwt) { return Compte.Role.valueOf(jwt.getClaimAsString("role")); }

    @GetMapping("/competences")
    List<Planning.Competence> competences() { return service.competences(); }

    @GetMapping("/lecons")
    List<PlanningService.VueLecon> lister(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) LocalDate date, @RequestParam(required = false) Long moniteurId,
            @RequestParam(required = false) Long vehiculeId, @RequestParam(required = false) LocalDate debut,
            @RequestParam(required = false) LocalDate fin, @RequestParam(required = false) Planning.Statut statut,
            @RequestParam(required = false) Long eleveId, @RequestParam(required = false) String lieu) {
        return service.lister(id(jwt), role(jwt), date, moniteurId, vehiculeId, debut, fin, statut, eleveId, lieu);
    }

    @PostMapping("/lecons/{id}/demarrage")
    PlanningService.VueLecon demarrer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.transition(id(jwt), id, Planning.Statut.EN_COURS);
    }

    @PostMapping("/lecons/{id}/fin")
    PlanningService.VueLecon terminer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.transition(id(jwt), id, Planning.Statut.TERMINEE);
    }

    @PostMapping("/lecons/{id}/absence")
    PlanningService.VueLecon absence(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.transition(id(jwt), id, Planning.Statut.ABSENT);
    }

    record Note(@NotBlank @Size(max = 80) String competence, @NotNull @Min(0) @Max(4) Integer niveau,
                @Size(max = 1000) String commentaire) {}

    @PostMapping("/lecons/{id}/evaluations")
    @ResponseStatus(HttpStatus.CREATED)
    Planning.Evaluation evaluer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                 @RequestBody @Valid Note note) {
        return service.evaluer(id(jwt), new Planning.Evaluation(id, note.competence().strip(),
                note.niveau(), note.commentaire()));
    }

    @GetMapping("/eleves/{id}/livret")
    List<Planning.Evaluation> livret(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.livret(id(jwt), role(jwt), id);
    }

    @GetMapping("/eleves/soldes")
    List<Planning.Forfait> soldes(@RequestParam(defaultValue = "false") boolean epuises,
                                  @RequestParam(required = false) LocalDate echeance) {
        return service.soldes(epuises, echeance);
    }

    @GetMapping("/vehicules/disponibles")
    List<Planning.Vehicule> vehicules(@RequestParam(required=false) String categorie,
            @RequestParam(required=false) String boite, @RequestParam(required=false) java.time.LocalDateTime debut,
            @RequestParam(required=false) Integer dureeMinutes) {
        return service.vehicules(categorie, boite, debut, dureeMinutes);
    }

    @GetMapping("/statistiques")
    PlanningService.Statistiques statistiques(@RequestParam(required = false) LocalDate debut,
                                              @RequestParam(required = false) LocalDate fin) {
        return service.statistiques(debut, fin);
    }
}
