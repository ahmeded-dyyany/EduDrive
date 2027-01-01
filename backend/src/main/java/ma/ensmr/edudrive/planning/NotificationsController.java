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

import java.util.UUID;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
class NotificationsController {
    private final JdbcClient jdbc;

    NotificationsController(JdbcClient jdbc) { this.jdbc = jdbc; }

    record Appareil(@NotBlank @Size(max=4096) String jeton) {}
    record Inscription(UUID id) {}
    record Preferences(@NotNull Boolean push) {}

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    @PostMapping("/moi/appareils")
    Inscription inscrire(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Appareil appareil) {
        long id = acteur(jwt);
        var cle = jdbc.sql("""
                INSERT INTO appareil (id,utilisateur_id,jeton) VALUES (?,?,?)
                ON CONFLICT (jeton) DO UPDATE SET inscrit_le=now()
                WHERE appareil.utilisateur_id=excluded.utilisateur_id RETURNING id
                """).params(UUID.randomUUID(),id,appareil.jeton()).query(UUID.class).optional()
                .orElseThrow(() -> ErreurApi.conflit("APPAREIL_DEJA_LIE","Déconnectez l’ancien compte sur cet appareil.",null));
        return new Inscription(cle);
    }

    @DeleteMapping("/moi/appareils/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void retirer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        jdbc.sql("DELETE FROM appareil WHERE utilisateur_id=? AND id=?").params(acteur(jwt),id).update();
    }

    @GetMapping("/moi/preferences")
    Preferences preferences(@AuthenticationPrincipal Jwt jwt) {
        return new Preferences(jdbc.sql("SELECT active FROM preference WHERE utilisateur_id=? AND canal='PUSH'")
                .param(acteur(jwt)).query(Boolean.class).optional().orElse(true));
    }

    @PutMapping("/moi/preferences")
    Preferences regler(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Preferences p) {
        jdbc.sql("""
                INSERT INTO preference(utilisateur_id,canal,active) VALUES (?,'PUSH',?)
                ON CONFLICT (utilisateur_id,canal) DO UPDATE SET active=excluded.active
                """).params(acteur(jwt),p.push()).update();
        if (!p.push()) {
            jdbc.sql("""
                    DELETE FROM envoi_push WHERE envoye_le IS NULL AND appareil_id IN
                    (SELECT id FROM appareil WHERE utilisateur_id=?)
                    """).param(acteur(jwt)).update();
        }
        return p;
    }

    @PostMapping("/moi/notifications/{id}/lecture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void lire(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        if (jdbc.sql("UPDATE notification SET lue_le=coalesce(lue_le, now()) WHERE id=? AND destinataire_id=?")
                .params(id,acteur(jwt)).update() == 0) throw ErreurApi.introuvable("id");
    }
}
