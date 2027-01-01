package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class ReservationController {
    private final ReservationService service;

    ReservationController(ReservationService service) {
        this.service = service;
    }

    record Demande(@Positive long creneauId, @Positive long moniteurId, @Positive long vehiculeId,
                   @Positive int dureeMinutes, @NotBlank @Pattern(regexp = "[a-zA-Z0-9_-]{1,80}") String operationId) {}

    @GetMapping("/creneaux")
    List<ReservationService.Offre> disponibilites(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) LocalDate date, @RequestParam(required = false) Long moniteurId,
            @RequestParam(required = false) String type, @RequestParam(required = false) Integer dureeMinutes) {
        return service.offres(Long.parseLong(jwt.getSubject()), date, moniteurId, type, dureeMinutes);
    }

    @GetMapping("/creneaux/suggestions")
    List<ReservationService.Suggestion> suggerer(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required=false) Long moniteurId, @RequestParam(required=false) String lieu) {
        return service.suggerer(Long.parseLong(jwt.getSubject()),moniteurId,lieu);
    }

    @GetMapping("/moi/forfait")
    Planning.Forfait forfait(@AuthenticationPrincipal Jwt jwt) {
        return service.forfait(Long.parseLong(jwt.getSubject()));
    }

    @PostMapping("/lecons")
    ResponseEntity<ReservationService.Confirmation> reserver(@AuthenticationPrincipal Jwt jwt,
                                                             @Valid @RequestBody Demande demande) {
        var resultat = service.reserver(Long.parseLong(jwt.getSubject()), demande);
        return ResponseEntity.status(resultat.nouvelle() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(resultat.confirmation());
    }

    @GetMapping("/lecons/{id}/annulation")
    ReservationService.Annulation apercu(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.apercu(Long.parseLong(jwt.getSubject()), id);
    }

    record Position(int position) {}

    @PostMapping("/creneaux/{id}/attente")
    Position attendre(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return new Position(service.rejoindre(Long.parseLong(jwt.getSubject()), id));
    }

    @PostMapping("/lecons/{id}/annulation")
    ReservationService.Annulation annuler(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.annuler(Long.parseLong(jwt.getSubject()), id, null);
    }

    enum Motif { METEO, PANNE_AUTO_ECOLE }
    record ExceptionAnnulation(@NotNull Motif motif) {}

    @PostMapping("/lecons/{id}/annulation-exceptionnelle")
    ReservationService.Annulation annulerException(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                                   @Valid @RequestBody ExceptionAnnulation demande) {
        return service.annuler(Long.parseLong(jwt.getSubject()), id, demande.motif().name());
    }
}
