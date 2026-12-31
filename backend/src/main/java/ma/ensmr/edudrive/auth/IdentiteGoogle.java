package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

@Component
@Profile("p1")
public class IdentiteGoogle {
    private final JwtDecoder decodeur;
    private final String clientId;

    IdentiteGoogle(@Value("${edudrive.google-client-id:}") String clientId) {
        this.clientId = clientId;
        var google = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        google.setJwtValidator(JwtValidators.createDefaultWithIssuer("https://accounts.google.com"));
        decodeur = google;
    }

    public String verifier(String idToken) {
        if (clientId.isBlank()) {
            throw new ErreurApi(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_NON_CONFIGURE",
                    "La connexion Google est indisponible.", null);
        }
        try {
            return sujet(decodeur.decode(idToken), clientId);
        } catch (JwtException | IllegalArgumentException e) {
            throw ErreurApi.authentification();
        }
    }

    static String sujet(Jwt jwt, String clientId) {
        if (jwt.getAudience() == null || !jwt.getAudience().equals(java.util.List.of(clientId))
                || jwt.getExpiresAt() == null || jwt.getIssuedAt() == null
                || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw ErreurApi.authentification();
        }
        return jwt.getSubject();
    }
}
