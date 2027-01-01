package ma.ensmr.edudrive.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("livraison")
@RequestMapping("/admin/totp")
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
class FacteurController {
    private final Facteurs facteurs;
    private final Authentification auth;
    private final LimitesAuth limites;
    private final Planning planning;
    private final Jetons jetons;

    FacteurController(Facteurs facteurs, Authentification auth, LimitesAuth limites, Planning planning, Jetons jetons) {
        this.facteurs = facteurs;
        this.auth = auth;
        this.limites = limites;
        this.planning = planning;
        this.jetons = jetons;
    }

    record Confirmation(@NotBlank @Size(max=72) String motDePasse) {}
    record Activation(@NotBlank @Pattern(regexp="[0-9]{6}") String code) {}

    @PostMapping("/enrolement")
    Facteurs.Inscription preparer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Confirmation demande) {
        long id = Long.parseLong(jwt.getSubject());
        auth.confirmer(id,demande.motDePasse());
        return facteurs.preparer(id);
    }

    @PostMapping("/activation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void activer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Activation demande) {
        long id = Long.parseLong(jwt.getSubject());
        limites.compter(LimitesAuth.Action.SECOND_FACTEUR,jwt.getSubject());
        if (!facteurs.verifier(id,demande.code(),true)) throw ErreurApi.authentification();
        planning.tracer(id,"RENOUVELLEMENT_TOTP",id,"Appareil remplacé");
        jetons.revoquer(id);
    }
}
