package ma.ensmr.edudrive.dossier;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import ma.ensmr.edudrive.auth.Comptes;
import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("postgres")
@Transactional
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
class FilDossierController {
    private final JdbcClient jdbc;
    private final Planning planning;
    private final Comptes comptes;

    FilDossierController(JdbcClient jdbc, Planning planning, Comptes comptes) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.comptes = comptes;
    }

    record Texte(@NotBlank @Size(max=2000) String texte) {}
    record Message(long id, long auteurId, String texte, java.time.OffsetDateTime envoi) {}

    private long dossier(long auteur, Long id) {
        if (id==null) return auteur;
        return jdbc.sql("SELECT id FROM eleve WHERE id=?").param(id).query(Long.class)
                .optional().orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    @GetMapping({"/moi/messages-dossier","/dossiers/{id}/messages"})
    List<Message> lire(@AuthenticationPrincipal Jwt jwt, @PathVariable(required=false) Long id) {
        long auteur = Long.parseLong(jwt.getSubject());
        long eleve = dossier(auteur,id);
        planning.tracer(auteur,"LECTURE_DISCUSSION",eleve,"Dossier");
        return jdbc.sql("SELECT id,auteur_id,texte,envoi FROM message WHERE dossier_id=? ORDER BY id")
                .param(eleve).query(Message.class).list();
    }

    @PostMapping({"/moi/messages-dossier","/dossiers/{id}/messages"})
    Message envoyer(@AuthenticationPrincipal Jwt jwt, @PathVariable(required=false) Long id,
                    @Valid @RequestBody Texte contenu) {
        long auteur = Long.parseLong(jwt.getSubject());
        long eleve = dossier(auteur,id);
        var destinataires = id==null ? comptes.actifs(Compte.Role.SECRETAIRE) : List.of(eleve);
        if (destinataires.isEmpty()) throw ErreurApi.conflit("SECRETARIAT_ABSENT","Aucun secrétaire actif.",null);
        var message = jdbc.sql("""
                INSERT INTO message(dossier_id,auteur_id,destinataire_id,texte) VALUES (?,?,?,?)
                RETURNING id,auteur_id,texte,envoi
                """).params(eleve,auteur,destinataires.iterator().next(),contenu.texte().strip()).query(Message.class).single();
        destinataires.forEach(dest -> planning.alerter(dest,"MESSAGE-"+message.id(),"Nouveau message de dossier."));
        planning.tracer(auteur,"MESSAGE_DOSSIER",eleve,"Envoi");
        return message;
    }
}
