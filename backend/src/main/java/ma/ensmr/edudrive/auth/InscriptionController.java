package ma.ensmr.edudrive.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("p1")
@RequestMapping("/auth")
class InscriptionController {
    private final InscriptionService service;

    InscriptionController(InscriptionService service) {
        this.service = service;
    }

    record Inscription(@NotBlank @Size(max = 180) String contact, @NotBlank @Size(max = 90) String nom,
                       @NotBlank @Size(max = 72) String motDePasse) {}
    record Contact(@NotBlank @Size(max = 180) String contact) {}
    record Activation(@NotBlank @Size(max = 180) String contact, @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    record Reinitialisation(@NotBlank @Size(max = 180) String contact,
                            @NotBlank @Pattern(regexp = "[0-9]{6}|[A-Za-z0-9_-]{43}") String code,
                            @NotBlank @Size(max = 72) String motDePasse) {}

    @PostMapping("/inscription")
    @ResponseStatus(HttpStatus.CREATED)
    InscriptionService.Envoi inscrire(@Valid @RequestBody Inscription requete) {
        return service.inscrire(requete.contact(), requete.nom(), requete.motDePasse());
    }

    @PostMapping("/activation/renvoi")
    @ResponseStatus(HttpStatus.ACCEPTED)
    InscriptionService.Envoi renvoyer(@Valid @RequestBody Contact requete) {
        return service.renvoyer(requete.contact());
    }

    @PostMapping("/activation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activer(@Valid @RequestBody Activation requete) {
        service.activer(requete.contact(), requete.code());
    }

    @PostMapping("/mot-de-passe/oublie")
    @ResponseStatus(HttpStatus.ACCEPTED)
    InscriptionService.Envoi oublier(@Valid @RequestBody Contact requete) {
        return service.oublier(requete.contact());
    }

    @PostMapping("/mot-de-passe/reinitialisation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reinitialiser(@Valid @RequestBody Reinitialisation requete) {
        service.reinitialiser(requete.contact(), requete.code(), requete.motDePasse());
    }
}
