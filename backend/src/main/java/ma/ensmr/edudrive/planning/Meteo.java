package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.HashMap;
import java.util.Map;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class Meteo {
    record Ecole(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                 @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    record Horaire(LocalDateTime[] time, @com.fasterxml.jackson.annotation.JsonProperty("weather_code") Integer[] codes,
                   Double[] visibility) {}
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    record Previsions(Horaire hourly) {}
    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final Planning planning;
    private final TransactionTemplate transaction;
    private final Clock horloge;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    Meteo(JdbcClient jdbc, ObjectMapper json, Planning planning, TransactionTemplate transaction, Clock horloge) {
        this.jdbc = jdbc;
        this.json = json;
        this.planning = planning;
        this.transaction = transaction;
        this.horloge = horloge.withZone(ZoneId.of("Africa/Casablanca"));
    }

    @PutMapping("/admin/meteo")
    @org.springframework.transaction.annotation.Transactional
    Ecole configurer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Ecole ecole) {
        jdbc.sql("""
                INSERT INTO parametre(cle,valeur) VALUES ('meteo',?::jsonb)
                ON CONFLICT (cle) DO UPDATE SET valeur=excluded.valeur
                """).param(json.writeValueAsString(ecole)).update();
        planning.tracer(Long.parseLong(jwt.getSubject()),"CONFIGURATION_METEO",0,"Coordonnées de l’école");
        return ecole;
    }

    @Scheduled(fixedDelayString="${edudrive.meteo-frequence:1800000}", initialDelayString="${edudrive.meteo-frequence:1800000}")
    void verifier() {
        var configuration = jdbc.sql("SELECT valeur::text FROM parametre WHERE cle='meteo'").query(String.class).optional();
        if (configuration.isEmpty()) return;
        var ecole = json.readValue(configuration.get(), Ecole.class);
        try {
            var uri = URI.create("https://api.open-meteo.com/v1/forecast?latitude=" + ecole.latitude()
                    + "&longitude=" + ecole.longitude()
                    + "&hourly=weather_code,visibility&timezone=Africa%2FCasablanca&forecast_days=2");
            var requete = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build();
            var reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
            if (reponse.statusCode() != 200) throw new java.io.IOException("Prévisions indisponibles");
            appliquer(json.readValue(reponse.body(), Previsions.class).hourly());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | RuntimeException e) {
            LoggerFactory.getLogger(Meteo.class).warn("Vérification météo impossible ({})", e.getClass().getSimpleName());
        }
    }

    static String risque(Integer code, Double visibilite) {
        if (code == null) return null;
        if (code >= 95 && code <= 99) return "Orage";
        if ((code == 45 || code == 48) && visibilite != null && visibilite < 200) return "Brouillard dense";
        return null;
    }

    void appliquer(Horaire horaire) {
        if (horaire == null || horaire.time() == null || horaire.codes() == null || horaire.visibility() == null
                || horaire.time().length != horaire.codes().length || horaire.time().length != horaire.visibility().length) {
            throw new IllegalArgumentException("Prévisions incomplètes");
        }
        Map<LocalDateTime,String> risques = new HashMap<>();
        for (int i = 0; i < horaire.time().length; i++) {
            String risque = risque(horaire.codes()[i], horaire.visibility()[i]);
            if (risque != null) risques.put(horaire.time()[i], risque);
        }
        if (risques.isEmpty()) return;
        transaction.executeWithoutResult(status -> {
            planning.verrouiller();
            var maintenant = LocalDateTime.now(horloge);
            for (var l : planning.lecons()) {
                var c = l.creneau();
                if (l.statut() != Planning.Statut.CONFIRMEE || !c.debut().isAfter(maintenant)
                        || c.debut().isAfter(maintenant.plusHours(24))) continue;
                for (var heure = c.debut().truncatedTo(java.time.temporal.ChronoUnit.HOURS);
                        heure.isBefore(c.fin()); heure = heure.plusHours(1)) {
                    String risque = risques.get(heure);
                    if (risque == null) continue;
                    String cle = "METEO-" + l.id() + "-" + l.revision();
                    String message = risque + " prévu pour la leçon " + l.id()
                            + ". Contactez le secrétariat pour un report sans pénalité.";
                    planning.alerter(l.eleveId(), cle, message);
                    planning.alerter(c.moniteurId(), cle, message);
                    break;
                }
            }
        });
    }
}
