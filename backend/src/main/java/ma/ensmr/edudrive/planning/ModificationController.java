package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte.Role;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static ma.ensmr.edudrive.planning.Planning.*;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class ModificationController {
    private final ModificationService service;

    ModificationController(ModificationService service) {
        this.service = service;
    }

    record Demande(@Positive long creneauId, @NotBlank @Size(max = 250) String motif) {}
    record Arbitrage(@NotNull Decision decision, @NotBlank @Size(max = 250) String reponse,
                     @Positive Long creneauId) {}
    record Reponse(@NotNull Boolean accepter) {}

    private long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    private Role role(Jwt jwt) { return Role.valueOf(jwt.getClaimAsString("role")); }

    @PostMapping("/lecons/{id}/modifications")
    @ResponseStatus(HttpStatus.CREATED)
    Modification demander(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Demande d) {
        return service.demander(id(jwt), role(jwt), id, d.creneauId(), d.motif(), false);
    }

    @PostMapping("/lecons/{id}/report")
    @ResponseStatus(HttpStatus.CREATED)
    Modification reporter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Demande d) {
        return service.demander(id(jwt), role(jwt), id, d.creneauId(), d.motif(), true);
    }

    @GetMapping("/modifications")
    List<Modification> lister(@AuthenticationPrincipal Jwt jwt) {
        return service.lister(id(jwt), role(jwt));
    }

    @GetMapping("/modifications/{id}")
    Modification consulter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.consulter(id(jwt), role(jwt), id);
    }

    @PostMapping("/modifications/{id}/decision")
    Modification decider(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Arbitrage a) {
        if (a.decision() == Decision.EN_ATTENTE || (a.decision() == Decision.PROPOSEE) != (a.creneauId() != null)) {
            throw ErreurApi.refus("DECISION_INVALIDE", "Indiquez un créneau uniquement pour une contre-proposition.", "decision");
        }
        return service.decider(id(jwt), id, a.decision(), a.reponse().strip(), a.creneauId());
    }

    @PostMapping("/modifications/{id}/reponse")
    Modification repondre(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Reponse r) {
        return service.repondre(id(jwt), id, r.accepter());
    }

    @GetMapping("/moi/notifications")
    List<Notification> notifications(@AuthenticationPrincipal Jwt jwt) {
        return service.notifications(id(jwt));
    }

    @GetMapping("/moi/forfait/mouvements")
    List<Mouvement> mouvements(@AuthenticationPrincipal Jwt jwt) {
        return service.mouvements(id(jwt));
    }
}
