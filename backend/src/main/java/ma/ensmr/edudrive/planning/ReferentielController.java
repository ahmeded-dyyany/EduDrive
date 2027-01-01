package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
class ReferentielController {
    private final JdbcClient jdbc;
    private final Planning planning;
    private final QcmPostgres qcm;

    ReferentielController(JdbcClient jdbc, Planning planning, QcmPostgres qcm) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.qcm = qcm;
    }

    record Competence(@NotBlank @Size(max=80) String nom, @NotBlank @Pattern(regexp="D[1-4]") String domaine) {}
    record Compte(long id, String nom, String role, boolean actif, boolean suspendu) {}
    record Etat(@NotNull Boolean actif) {}

    @GetMapping("/admin/comptes")
    List<Compte> comptes(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue="0") int page,
                         @RequestParam(defaultValue="25") int taille) {
        if (page < 0 || taille < 1 || taille > 100) throw ErreurApi.refus("PAGE_INVALIDE","Vérifiez la pagination.","page");
        planning.tracer(Long.parseLong(jwt.getSubject()), "LECTURE_COMPTES", 0, "Page " + page);
        return jdbc.sql("SELECT id,nom,role,actif,suspendu FROM utilisateur ORDER BY id LIMIT ? OFFSET ?")
                .params(taille,(long)page*taille).query(Compte.class).list();
    }

    @PostMapping("/admin/competences")
    @ResponseStatus(HttpStatus.CREATED)
    void ajouter(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Competence c) {
        planning.verrouiller();
        jdbc.sql("INSERT INTO competence (nom,domaine) VALUES (?,?)").params(c.nom().strip(), c.domaine()).update();
        planning.tracer(Long.parseLong(jwt.getSubject()), "AJOUT_COMPETENCE", 0, c.nom().strip());
    }

    @PutMapping("/admin/competences/{nom}/etat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activer(@AuthenticationPrincipal Jwt jwt, @PathVariable String nom, @Valid @RequestBody Etat etat) {
        planning.verrouiller();
        if (jdbc.sql("UPDATE competence SET active=? WHERE nom=?").params(etat.actif(),nom).update() != 1) {
            throw ErreurApi.introuvable("nom");
        }
        planning.tracer(Long.parseLong(jwt.getSubject()), "ETAT_COMPETENCE", 0, nom + " " + etat.actif());
    }

    @GetMapping("/admin/qcm/questions")
    List<ExamensService.Corrige> questions() { return qcm.banque(); }

    @PutMapping("/admin/qcm/questions/{id}/etat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activerQuestion(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Etat etat) {
        if (jdbc.sql("UPDATE question SET active=? WHERE id=?").params(etat.actif(),id).update() != 1) {
            throw ErreurApi.introuvable("id");
        }
        planning.tracer(Long.parseLong(jwt.getSubject()), "ETAT_QUESTION", id, etat.actif().toString());
    }
}
