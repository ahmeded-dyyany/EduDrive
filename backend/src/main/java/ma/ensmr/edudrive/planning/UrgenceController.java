package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import ma.ensmr.edudrive.auth.Comptes;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
class UrgenceController {
    private final Planning planning;
    private final PlanningService service;
    private final Comptes comptes;
    private final JdbcClient jdbc;

    UrgenceController(Planning planning, PlanningService service, Comptes comptes, JdbcClient jdbc) {
        this.planning = planning;
        this.service = service;
        this.comptes = comptes;
        this.jdbc = jdbc;
    }

    record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                    @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    record Alerte(long id, long leconId, long moniteurId, double latitude, double longitude, OffsetDateTime instant) {}
    record Creation(long id, boolean nouvelle) {}

    @PostMapping("/lecons/{id}/urgence")
    Creation declencher(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Position position) {
        long moniteur = Long.parseLong(jwt.getSubject());
        planning.verrouiller();
        var lecon = service.leconDuMoniteur(moniteur, id);
        if (lecon.statut() != Planning.Statut.EN_COURS) {
            throw ErreurApi.conflit("HORS_SEANCE", "Une séance en cours est requise.", "id");
        }
        var existante = jdbc.sql("SELECT id FROM urgence_seance WHERE lecon_id=? AND prise_en_charge IS NULL")
                .param(id).query(Long.class).optional();
        if (existante.isPresent()) return new Creation(existante.get(), false);
        var equipe = comptes.actifs(Compte.Role.SECRETAIRE);
        if (equipe.isEmpty()) {
            throw new ErreurApi(HttpStatus.SERVICE_UNAVAILABLE, "SECRETARIAT_ABSENT", "Aucun secrétaire actif.", null);
        }
        long numero = jdbc.sql("""
                INSERT INTO urgence_seance (lecon_id,moniteur_id,latitude,longitude) VALUES (?,?,?,?) RETURNING id
                """).params(id, moniteur, position.latitude(), position.longitude()).query(Long.class).single();
        equipe.forEach(s -> planning.notifier(s, id, "Urgence sur la leçon " + id + ". Consultez les alertes."));
        planning.tracer(moniteur,"URGENCE",id,"Alerte " + numero);
        return new Creation(numero, true);
    }

    @GetMapping("/urgences")
    List<Alerte> ouvertes(@AuthenticationPrincipal Jwt jwt) {
        planning.tracer(Long.parseLong(jwt.getSubject()), "LECTURE_URGENCES", 0, "Alertes en cours");
        return jdbc.sql("""
                SELECT id, lecon_id, moniteur_id, latitude, longitude, instant
                FROM urgence_seance WHERE prise_en_charge IS NULL ORDER BY instant DESC
                """).query(Alerte.class).list();
    }

    @PostMapping("/urgences/{id}/prise-en-charge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void prendre(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        long secretaire = Long.parseLong(jwt.getSubject());
        var lecon = jdbc.sql("""
                UPDATE urgence_seance SET prise_en_charge=now(), secretaire_id=?
                WHERE id=? AND prise_en_charge IS NULL RETURNING lecon_id,moniteur_id
                """).params(secretaire, id).query((rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}).optional()
                .orElseThrow(() -> ErreurApi.conflit("URGENCE_INDISPONIBLE", "Actualisez les urgences.", "id"));
        planning.notifier(lecon[1], lecon[0], "Votre alerte est prise en charge par le secrétariat.");
        planning.tracer(secretaire, "PRISE_EN_CHARGE", id, "Urgence");
    }
}
