package ma.ensmr.edudrive.auth;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("p1")
class AuthController {
    private final Authentification auth;
    private final Jetons jetons;

    AuthController(Authentification auth, Jetons jetons) {
        this.auth = auth;
        this.jetons = jetons;
    }

    record Connexion(@NotBlank @Size(max = 180) String contact, @NotBlank @Size(max = 72) String motDePasse) {}
    record Code(@NotBlank String defiId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    record Renouvellement(@NotBlank @Size(max = 4096) String refreshToken) {}
    record Profil(long id, String role) {}

    @PostMapping("/auth/connexion")
    ResponseEntity<?> connecter(@Valid @RequestBody Connexion demande) {
        return reponse(auth.connecter(demande.contact(), demande.motDePasse()));
    }

    static ResponseEntity<?> reponse(Object resultat) {
        return ResponseEntity.status(resultat instanceof Authentification.Verification ? HttpStatus.ACCEPTED : HttpStatus.OK)
                .body(resultat);
    }

    @PostMapping("/auth/totp")
    Jetons.Reponse verifier(@Valid @RequestBody Code demande) {
        return auth.verifier(demande.defiId(), demande.code());
    }

    @PostMapping("/auth/renouvellement")
    Jetons.Reponse renouveler(@Valid @RequestBody Renouvellement demande) {
        return jetons.renouveler(demande.refreshToken());
    }

    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/moi")
    Profil moi(@AuthenticationPrincipal Jwt jwt) {
        return new Profil(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("role"));
    }

    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/auth/deconnexion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deconnecter(@AuthenticationPrincipal Jwt jwt) {
        jetons.fermer(jwt);
    }
}
