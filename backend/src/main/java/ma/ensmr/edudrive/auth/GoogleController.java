package ma.ensmr.edudrive.auth;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("p1")
class GoogleController {
    private final IdentiteGoogle google;
    private final Comptes comptes;
    private final Authentification auth;

    GoogleController(IdentiteGoogle google, Comptes comptes, Authentification auth) {
        this.google = google;
        this.comptes = comptes;
        this.auth = auth;
    }

    record Demande(@NotBlank @Size(max = 8192) String idToken) {}
    record Liaison(@NotBlank @Size(max = 8192) String idToken, @NotBlank @Size(max = 72) String motDePasse) {}

    @PostMapping("/moi/google")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void lier(@AuthenticationPrincipal Jwt session, @Valid @RequestBody Liaison demande) {
        long id = Long.parseLong(session.getSubject());
        auth.confirmer(id, demande.motDePasse());
        comptes.lierGoogle(id, google.verifier(demande.idToken()));
    }

    @PostMapping("/auth/google")
    ResponseEntity<?> connecter(@Valid @RequestBody Demande demande) {
        String sujet = google.verifier(demande.idToken());
        Compte compte = comptes.parGoogle(sujet).orElseThrow(ErreurApi::authentification);
        return AuthController.reponse(auth.terminer(compte));
    }
}
