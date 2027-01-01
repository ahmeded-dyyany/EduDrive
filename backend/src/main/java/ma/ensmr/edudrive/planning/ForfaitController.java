package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static ma.ensmr.edudrive.planning.Planning.*;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class ForfaitController {
    private final ForfaitService service;

    ForfaitController(ForfaitService service) { this.service = service; }
    private long id(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    record Attribution(@Positive long modeleId) {}
    record Prolongation(@NotNull LocalDate finValidite, @NotBlank @Size(max = 180) String motif) {}
    record Ajustement(@Min(-10000) @Max(10000) int minutes, @NotBlank @Size(max = 250) String motif) {}
    record Autorisation(@Positive long creneauId, @NotBlank @Pattern(regexp = "[a-zA-Z0-9_-]{1,80}") String operationId,
                       @NotBlank @Size(max = 250) String motif) {}

    @GetMapping("/forfaits/modeles")
    List<Modele> modeles() { return service.modeles(); }

    @GetMapping("/eleves/{eleveId}/forfait/mouvements")
    @io.swagger.v3.oas.annotations.Operation(summary = "Historique du forfait d’un élève pour le secrétariat",
            description = "Mouvements du plus récent au plus ancien. Un forfait sans mouvement renvoie une liste vide.")
    List<Mouvement> historique(@AuthenticationPrincipal Jwt jwt, @PathVariable long eleveId) {
        return service.historique(id(jwt), eleveId);
    }

    @PostMapping("/eleves/{eleveId}/forfait")
    @ResponseStatus(HttpStatus.CREATED)
    Forfait attribuer(@AuthenticationPrincipal Jwt jwt, @PathVariable long eleveId, @Valid @RequestBody Attribution a) {
        return service.attribuer(id(jwt), eleveId, a.modeleId());
    }

    @PostMapping("/eleves/{eleveId}/forfait/prolongation")
    Forfait prolonger(@AuthenticationPrincipal Jwt jwt, @PathVariable long eleveId, @Valid @RequestBody Prolongation p) {
        return service.prolonger(id(jwt), eleveId, p.finValidite(), p.motif().strip());
    }

    @PostMapping("/eleves/{eleveId}/forfait/ajustements")
    Forfait ajuster(@AuthenticationPrincipal Jwt jwt, @PathVariable long eleveId, @Valid @RequestBody Ajustement a) {
        return service.ajuster(id(jwt), eleveId, a.minutes(), a.motif().strip());
    }

    @PostMapping("/eleves/{eleveId}/derogations")
    @ResponseStatus(HttpStatus.CREATED)
    Derogation autoriser(@AuthenticationPrincipal Jwt jwt, @PathVariable long eleveId, @Valid @RequestBody Autorisation a) {
        return service.autoriser(id(jwt), eleveId, a.creneauId(), a.operationId(), a.motif().strip());
    }
}
