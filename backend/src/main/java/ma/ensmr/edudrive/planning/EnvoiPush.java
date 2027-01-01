package ma.ensmr.edudrive.planning;

import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Component
@Profile("postgres")
@ConditionalOnProperty(name="edudrive.fcm.projet")
class EnvoiPush {
    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final GoogleCredentials credentials;
    private final URI url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    EnvoiPush(JdbcClient jdbc, ObjectMapper json, @Value("${edudrive.fcm.projet}") String projet) throws IOException {
        this.jdbc = jdbc;
        this.json = json;
        if (!projet.matches("[a-z0-9-]{6,40}")) throw new IllegalArgumentException("Projet Firebase invalide");
        this.url = URI.create("https://fcm.googleapis.com/v1/projects/" + projet + "/messages:send");
        this.credentials = GoogleCredentials.getApplicationDefault()
                .createScoped("https://www.googleapis.com/auth/firebase.messaging");
    }

    record Envoi(long notificationId, UUID appareilId, String jeton) {}

    @Scheduled(fixedDelay=15000)
    void transmettre() {
        var envois = jdbc.sql("""
                WITH selection AS (
                    SELECT notification_id,appareil_id FROM envoi_push
                    WHERE envoye_le IS NULL AND essais < 5 AND prochain_essai <= now()
                    ORDER BY prochain_essai LIMIT 10 FOR UPDATE SKIP LOCKED
                )
                UPDATE envoi_push p SET essais=p.essais+1,
                    prochain_essai=now() + interval '2 minutes' * (p.essais+1)
                FROM selection s, appareil a, utilisateur u
                WHERE p.notification_id=s.notification_id AND p.appareil_id=s.appareil_id
                    AND a.id=p.appareil_id AND u.id=a.utilisateur_id AND u.actif
                RETURNING p.notification_id,p.appareil_id,a.jeton
                """).query(Envoi.class).list();
        for (var envoi : envois) {
            try {
                credentials.refreshIfExpired();
                String corps = json.writeValueAsString(Map.of("message", Map.of("token", envoi.jeton(),
                        "notification", Map.of("title","EduDrive","body","Une nouvelle notification est disponible."),
                        "data",Map.of("notificationId",Long.toString(envoi.notificationId())))));
                var requete = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10))
                        .header("Authorization","Bearer " + credentials.getAccessToken().getTokenValue())
                        .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(corps)).build();
                var reponse = http.send(requete, HttpResponse.BodyHandlers.ofString());
                if (reponse.statusCode() == 200) {
                    jdbc.sql("UPDATE envoi_push SET envoye_le=now() WHERE notification_id=? AND appareil_id=?")
                            .params(envoi.notificationId(),envoi.appareilId()).update();
                } else if (reponse.statusCode() == 404 && reponse.body().contains("UNREGISTERED")) {
                    jdbc.sql("DELETE FROM appareil WHERE id=? AND jeton=?").params(envoi.appareilId(),envoi.jeton()).update();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException e) {
                org.slf4j.LoggerFactory.getLogger(EnvoiPush.class).warn("Envoi push différé ({})",e.getClass().getSimpleName());
            }
        }
    }
}
