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
    private final ExamensService examens;
    private final ma.ensmr.edudrive.persistence.Roles roles;

    ReferentielController(JdbcClient jdbc, Planning planning, QcmPostgres qcm, ExamensService examens,
                         ma.ensmr.edudrive.persistence.Roles roles) {
        this.roles = roles;
        this.examens = examens;
        this.jdbc = jdbc;
        this.planning = planning;
        this.qcm = qcm;
    }

    record Competence(@NotBlank @Size(max=80) String nom, @NotBlank @Pattern(regexp="D[1-4]") String domaine) {}
    record Compte(long id, String nom, String role, boolean actif, boolean suspendu) {}
    record Etat(@NotNull Boolean actif) {}

    @GetMapping("/admin/audit")
    List<java.util.Map<String,Object>> journal(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required=false) Long auteur, @RequestParam(required=false) String action,
            @RequestParam(required=false) java.time.LocalDate jour,
            @RequestParam(defaultValue="0") int page) {
        if (page<0) throw ErreurApi.refus("PAGE_INVALIDE","La page doit être positive ou nulle.","page");
        var lignes = jdbc.sql("""
                SELECT id,auteur_id,action,cible,instant,motif,host(ip) AS ip,avant::text,apres::text
                FROM audit WHERE (cast(:auteur AS bigint) IS NULL OR auteur_id=:auteur)
                AND (cast(:action AS text) IS NULL OR action=:action)
                AND (cast(:jour AS date) IS NULL OR instant::date=:jour)
                ORDER BY id DESC LIMIT 50 OFFSET :decalage
                """).param("auteur",auteur).param("action",action).param("jour",jour)
                .param("decalage",50L*page).query().listOfRows();
        planning.tracer(Long.parseLong(jwt.getSubject()),"LECTURE_AUDIT",0,"Page "+page);
        return lignes;
    }

    @GetMapping("/admin/comptes/{id}/roles")
    List<String> roles(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        var resultat = roles.duCompte(id);
        if (resultat.isEmpty()) throw ErreurApi.introuvable("id");
        planning.tracer(Long.parseLong(jwt.getSubject()),"LECTURE_ROLES",id,"Rôles du compte");
        return resultat;
    }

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

    @PutMapping("/admin/qcm/questions/{id}")
    ExamensService.Corrige remplacer(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,
                                      @Valid @RequestBody ExamensController.Nouvelle demande) {
        planning.verrouiller();
        if (jdbc.sql("UPDATE question SET active=false WHERE id=? AND active").param(id).update()!=1) {
            throw ErreurApi.conflit("QUESTION_INACTIVE","Actualisez la banque de questions.","id");
        }
        var nouvelle = examens.ajouter(demande);
        jdbc.sql("UPDATE question SET precedente=? WHERE id=?").params(id,nouvelle.question().id()).update();
        planning.tracer(Long.parseLong(jwt.getSubject()),"REVISION_QUESTION",id,"Version "+nouvelle.question().id());
        return nouvelle;
    }

    @PutMapping("/admin/qcm/questions/{id}/etat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activerQuestion(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Etat etat) {
        if (jdbc.sql("UPDATE question SET active=? WHERE id=? AND NOT EXISTS(SELECT FROM question WHERE precedente=?)")
                .params(etat.actif(),id,id).update() != 1) {
            throw ErreurApi.introuvable("id");
        }
        planning.tracer(Long.parseLong(jwt.getSubject()), "ETAT_QUESTION", id, etat.actif().toString());
    }
}
