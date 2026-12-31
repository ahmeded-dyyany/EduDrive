package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.*;

import static ma.ensmr.edudrive.planning.ExamensService.*;


@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
class ExamensController {
    private final ExamensService examens;

    ExamensController(ExamensService examens) { this.examens = examens; }

    record Nouvelle(@NotBlank @Size(max=80) String theme, @Min(1) @Max(5) int difficulte,
                    @NotBlank @Size(max=1000) String enonce,
                    @NotNull @Size(min=2,max=8) List<@NotBlank @Size(max=400) String> choix,
                    @Size(max=500) @Pattern(regexp="https://[^ ]+") String image,
                    @NotNull @Min(0) Integer solution, @NotBlank @Size(max=2000) String explication) {}
    record Reglage(@Min(1) @Max(100) int seuil, @Min(5) @Max(600) int secondesParQuestion) {}
    record Demande(@NotNull Mode mode, @Min(1) @Max(100) int nombre, @Size(max=80) String theme,
                   @Min(1) @Max(5) Integer difficulte) {}
    record Copie(@NotNull @Size(max=100) Map<Long,@NotNull Integer> reponses) {}

    @PostMapping("/admin/qcm/questions")
    @ResponseStatus(HttpStatus.CREATED)
    Corrige ajouter(@Valid @RequestBody Nouvelle question) { return examens.ajouter(question); }

    @PostMapping("/admin/qcm/parametres")
    Parametres regler(@Valid @RequestBody Reglage p) { return examens.configurer(p.seuil(),p.secondesParQuestion()); }

    @PostMapping("/qcm")
    @ResponseStatus(HttpStatus.CREATED)
    Sujet commencer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Demande demande) {
        return examens.commencer(Long.parseLong(jwt.getSubject()),demande);
    }

    @GetMapping("/qcm/courant")
    Sujet courant(@AuthenticationPrincipal Jwt jwt) { return examens.courant(Long.parseLong(jwt.getSubject())); }

    @PostMapping("/qcm/{id}/correction")
    Resultat corriger(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Copie copie) {
        return examens.corriger(Long.parseLong(jwt.getSubject()),id,copie.reponses());
    }

    @GetMapping("/qcm/historique")
    List<Resultat> historique(@AuthenticationPrincipal Jwt jwt) { return examens.historique(Long.parseLong(jwt.getSubject())); }

    @GetMapping("/qcm/themes")
    List<BilanTheme> themes(@AuthenticationPrincipal Jwt jwt) { return examens.themes(Long.parseLong(jwt.getSubject())); }
}
