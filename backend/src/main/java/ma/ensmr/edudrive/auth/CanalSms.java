package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

@Component
@Profile("postgres")
@ConditionalOnProperty(name="edudrive.twilio.sid")
class CanalSms {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final URI url;
    private final String autorisation;
    private final String expediteur;

    CanalSms(@Value("${edudrive.twilio.sid}") String sid,
             @Value("${edudrive.twilio.token}") String token,
             @Value("${edudrive.twilio.expediteur}") String expediteur) {
        if (!sid.matches("AC[a-fA-F0-9]{32}") || token.isBlank() || expediteur.isBlank()) {
            throw new IllegalArgumentException("Configuration SMS invalide");
        }
        this.expediteur = expediteur;
        this.url = URI.create("https://api.twilio.com/2010-04-01/Accounts/" + sid + "/Messages.json");
        this.autorisation = "Basic " + Base64.getEncoder().encodeToString((sid+":"+token).getBytes(StandardCharsets.UTF_8));
    }

    void envoyer(String numero, String code) {
        String corps = "To=" + encoder(numero) + "&From=" + encoder(expediteur)
                + "&Body=" + encoder("EduDrive : code d’activation " + code + ". Valable 10 minutes.");
        var requete = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10))
                .header("Authorization",autorisation).header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(corps)).build();
        try {
            if (client.send(requete,HttpResponse.BodyHandlers.discarding()).statusCode() == 201) return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException e) {
            // La réponse publique reste identique quel que soit l’échec du fournisseur.
        }
        throw new ErreurApi(HttpStatus.SERVICE_UNAVAILABLE,"SMS_INDISPONIBLE","Envoi du SMS indisponible.",null);
    }

    private String encoder(String valeur) { return URLEncoder.encode(valeur, StandardCharsets.UTF_8); }
}
