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
    private final Comptes comptes;
    private final ma.ensmr.edudrive.planning.Planning planning;

    AuthController(Authentification auth, Jetons jetons, Comptes comptes, ma.ensmr.edudrive.planning.Planning planning) {
        this.comptes = comptes;
        this.planning = planning;
        this.auth = auth;
        this.jetons = jetons;
    }

    record Connexion(@NotBlank @Size(max = 180) String contact, @NotBlank @Size(max = 72) String motDePasse) {}
    record Code(@NotBlank String defiId, @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    record Renouvellement(@NotBlank @Size(max = 4096) String refreshToken) {}
    record Profil(long id, String role) {}

    record Suspension(@NotBlank @Size(max=200) String motif) {}

    @PostMapping("/admin/comptes/{id}/suspension")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @org.springframework.transaction.annotation.Transactional
    void suspendre(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Suspension demande) {
        long auteur = Long.parseLong(jwt.getSubject());
        if (id == auteur) throw ma.ensmr.edudrive.api.ErreurApi.interdit();
        planning.verrouiller();
        comptes.parId(id).orElseThrow(() -> ma.ensmr.edudrive.api.ErreurApi.introuvable("id"));
        planning.tracer(auteur,"SUSPENSION",id,demande.motif());
        jetons.suspendre(id);
    }

    @PostMapping("/admin/comptes/{id}/reactivation")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @org.springframework.transaction.annotation.Transactional
    void reactiver(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Suspension demande) {
        planning.verrouiller();
        planning.tracer(Long.parseLong(jwt.getSubject()),"REACTIVATION",id,demande.motif());
        comptes.reactiver(id);
    }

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
