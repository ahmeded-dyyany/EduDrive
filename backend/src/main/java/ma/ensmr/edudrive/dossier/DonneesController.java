package ma.ensmr.edudrive.dossier;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ensmr.edudrive.auth.Authentification;
import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
class DonneesController {
    private final JdbcClient jdbc;
    private final Planning planning;
    private final Authentification auth;

    DonneesController(JdbcClient jdbc, Planning planning, Authentification auth) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.auth = auth;
    }

    record Confirmation(@NotBlank @Size(max=72) String motDePasse) {}
    record Demande(long id, long utilisateurId, String action, OffsetDateTime demandeeLe) {}

    @PostMapping("/moi/suppression")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Demande demander(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Confirmation confirmation) {
        long id = Long.parseLong(jwt.getSubject());
        auth.confirmer(id, confirmation.motDePasse());
        var demande = jdbc.sql("""
                INSERT INTO demande_donnees (utilisateur_id,action) VALUES (?,'SUPPRESSION')
                ON CONFLICT (utilisateur_id,action) WHERE traitee_le IS NULL
                DO UPDATE SET action=excluded.action RETURNING id,utilisateur_id,action,demandee_le
                """).param(id).query(Demande.class).single();
        planning.tracer(id, "DEMANDE_SUPPRESSION", id, "Demande " + demande.id());
        return demande;
    }

    @GetMapping("/admin/demandes-donnees")
    List<Demande> demandes(@AuthenticationPrincipal Jwt jwt) {
        planning.tracer(Long.parseLong(jwt.getSubject()), "LECTURE_DEMANDES", 0, "Demandes ouvertes");
        return jdbc.sql("""
                SELECT id,utilisateur_id,action,demandee_le FROM demande_donnees
                WHERE traitee_le IS NULL ORDER BY demandee_le, id
                """).query(Demande.class).list();
    }

    enum Decision { ACCEPTEE, REFUSEE }
    record Traitement(@jakarta.validation.constraints.NotNull Decision decision,
                      @NotBlank @Size(max=250) String motif) {}

    @PostMapping("/admin/demandes-donnees/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void traiter(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Traitement choix) {
        long auteur = Long.parseLong(jwt.getSubject());
        long titulaire = jdbc.sql("""
                UPDATE demande_donnees SET decision=?,motif=?,decidee_par=?,traitee_le=now()
                WHERE id=? AND utilisateur_id<>? AND traitee_le IS NULL AND action='SUPPRESSION'
                RETURNING utilisateur_id
                """).params(choix.decision().name(),choix.motif().strip(),auteur,id,auteur)
                .query(Long.class).optional().orElseThrow(() -> ma.ensmr.edudrive.api.ErreurApi.conflit(
                        "DEMANDE_INDISPONIBLE","Vérifiez la demande et son titulaire.","id"));
        planning.tracer(auteur,"DECISION_SUPPRESSION",id,choix.decision().name());
        planning.alerter(titulaire,"SUPPRESSION-"+id,"Décision sur votre demande de suppression disponible.");
    }

    @GetMapping("/moi/donnees")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    ResponseEntity<Map<String,Object>> exporter(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        var export = new LinkedHashMap<String,Object>();
        export.put("compte", jdbc.sql("""
                SELECT id,nom,contact,role,actif,adresse,telephone,email FROM utilisateur WHERE id=?
                """).param(id).query().singleRow());
        export.put("notifications", planning.notifications(id));
        export.put("demandes", jdbc.sql("""
                SELECT id,action,demandee_le,traitee_le,decision,motif FROM demande_donnees WHERE utilisateur_id=?
                """).param(id).query().listOfRows());
        export.put("messagesEnvoyes", jdbc.sql("""
                SELECT id,lecon_id,dossier_id,texte,envoi FROM message WHERE auteur_id=? ORDER BY id
                """).param(id).query().listOfRows());
        export.put("preferences", jdbc.sql("SELECT canal,active FROM preference WHERE utilisateur_id=?")
                .param(id).query().listOfRows());
        export.put("signalements", jdbc.sql("SELECT id,lecon_id,objet,statut FROM signalement WHERE auteur_id=?")
                .param(id).query().listOfRows());
        if ("MONITEUR".equals(jwt.getClaimAsString("role"))) {
            export.put("habilitations",jdbc.sql("SELECT categorie FROM habilitation WHERE moniteur_id=?")
                    .param(id).query(String.class).list());
            export.put("plages",planning.plages().stream().filter(p -> p.moniteurId()==id).toList());
        }
        if ("ELEVE".equals(jwt.getClaimAsString("role"))) {
            export.put("examensOfficiels",jdbc.sql("""
                    SELECT s.debut,s.lieu,c.resultat FROM candidat c JOIN session_examen s ON s.id=c.examen_id
                    WHERE c.eleve_id=?
                    """).param(id).query().listOfRows());
            export.put("examensBlancs",planning.bilans(id));
            export.put("permis", jdbc.sql("SELECT categorie,boite,referent_id FROM eleve WHERE id=?")
                    .param(id).query().singleRow());
            export.put("forfait", planning.forfait(id).orElse(null));
            export.put("mouvements", planning.mouvements(id));
            export.put("lecons", jdbc.sql("""
                    SELECT id,creneau_id,debut,duree_minutes,statut,debut_reel,fin_reelle
                    FROM reservation WHERE eleve_id=? ORDER BY debut,id
                    """).param(id).query().listOfRows());
            export.put("evaluations", planning.evaluations(id));
            export.put("examens", jdbc.sql("""
                    SELECT id,nature,debut,score,admis FROM examen WHERE eleve_id=? ORDER BY debut,id
                    """).param(id).query().listOfRows());
            export.put("pieces", jdbc.sql("""
                    SELECT nature,statut,expiration FROM document WHERE eleve_id=? AND lecon_id IS NULL
                    """).param(id).query().listOfRows());
        }
        planning.tracer(id, "EXPORT_DONNEES", id, "Export personnel");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=mes-donnees.json").body(export);
    }
}
