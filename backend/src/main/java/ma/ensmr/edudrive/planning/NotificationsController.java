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

    enum Famille { GENERAL, EXAMEN, MESSAGE, FORFAIT, PLANNING }
    record Choix(@NotNull Famille famille, @NotNull Boolean actif) {}

    @GetMapping("/moi/preferences/types")
    java.util.Map<Famille,Boolean> types(@AuthenticationPrincipal Jwt jwt) {
        var choix = new java.util.EnumMap<Famille,Boolean>(Famille.class);
        for (var f : Famille.values()) choix.put(f,true);
        jdbc.sql("SELECT canal,active FROM preference WHERE utilisateur_id=? AND left(canal,5)='PUSH_'")
                .param(acteur(jwt)).query((rs,i) -> new Choix(Famille.valueOf(rs.getString(1).substring(5)),rs.getBoolean(2)))
                .list().forEach(c -> choix.put(c.famille(),c.actif()));
        return choix;
    }

    @PutMapping("/moi/preferences/types")
    void choisir(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Choix c) {
        jdbc.sql("""
                INSERT INTO preference(utilisateur_id,canal,active) VALUES (?,?,?)
                ON CONFLICT(utilisateur_id,canal) DO UPDATE SET active=excluded.active
                """).params(acteur(jwt),"PUSH_"+c.famille(),c.actif()).update();
        if (!c.actif()) {
            jdbc.sql("""
                    DELETE FROM envoi_push p USING notification n WHERE p.notification_id=n.id
                    AND n.destinataire_id=? AND n.famille=? AND p.envoye_le IS NULL
                    """).params(acteur(jwt),c.famille().name()).update();
        }
    }

    @GetMapping("/moi/flash")
    java.util.List<java.util.Map<String,Object>> offres(@AuthenticationPrincipal Jwt jwt) {
        return jdbc.sql("""
                SELECT c.id AS "creneauId", c.moniteur_id AS "moniteurId", c.vehicule_id AS "vehiculeId",
                       c.duree_minutes AS "dureeMinutes", c.debut, c.lieu, f.expiration
                FROM place_flash f JOIN offre c ON c.id=f.creneau_id JOIN flotte v ON v.id=c.vehicule_id
                WHERE f.eleve_id=? AND f.expiration>now() AND c.debut>localtimestamp AND c.valide AND v.disponible
                  AND NOT EXISTS(SELECT FROM reservation r WHERE r.creneau_id=c.id AND r.statut<>'ANNULEE')
                ORDER BY f.expiration
                """).param(acteur(jwt)).query().listOfRows();
    }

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
