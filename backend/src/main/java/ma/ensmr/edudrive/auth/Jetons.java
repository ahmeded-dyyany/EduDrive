package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Profile("p1")
class Jetons {
    private static final String EMETTEUR = "edudrive-p1";
    private static final Duration ACCES = Duration.ofMinutes(15);
    private static final Duration RENOUVELLEMENT = Duration.ofDays(7);

    private final Clock horloge;
    private final Comptes comptes;
    private final JwtEncoder encodeur;
    private final JwtDecoder decodeur;
    private final Map<String, Session> sessions = new HashMap<>();

    private record Session(long compteId, String idRenouvellement, Instant expiration) {}

    record Reponse(String accessToken, String refreshToken, long expiresIn, long id, String role) {}

    Jetons(Clock horloge, Comptes comptes) throws GeneralSecurityException {
        this.horloge = horloge;
        this.comptes = comptes;
        // Clés éphémères pour la démonstration locale.
        var generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        var paire = generateur.generateKeyPair();
        var publique = (RSAPublicKey) paire.getPublic();
        encodeur = NimbusJwtEncoder.withKeyPair(publique, (RSAPrivateKey) paire.getPrivate()).build();
        var nimbus = NimbusJwtDecoder.withPublicKey(publique).build();
        nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMETTEUR));
        decodeur = nimbus;
    }

    synchronized Reponse ouvrir(Compte compte) {
        // Une réinitialisation peut avoir eu lieu pendant la vérification du mot de passe.
        if (!comptes.parId(compte.id()).filter(compte::equals).isPresent()) {
            throw ErreurApi.authentification();
        }
        sessions.values().removeIf(s -> !s.expiration().isAfter(horloge.instant()));
        return emettre(compte, UUID.randomUUID().toString());
    }

    synchronized Reponse renouveler(String token) {
        try {
            Jwt jwt = verifier(token, "refresh");
            String session = jwt.getClaimAsString("sid");
            if (!sessions.get(session).idRenouvellement().equals(jwt.getId())) {
                throw ErreurApi.authentification();
            }
            return emettre(compte(jwt), session);
        } catch (JwtException e) {
            throw ErreurApi.authentification();
        }
    }

    synchronized void fermer(Jwt jwt) {
        sessions.remove(jwt.getClaimAsString("sid"));
    }

    synchronized void suspendre(long id) {
        comptes.suspendre(id);
        revoquer(id);
    }

    synchronized void revoquer(long compteId) {
        sessions.values().removeIf(s -> s.compteId() == compteId);
    }

    synchronized Jwt verifierAcces(String token) {
        return verifier(token, "access");
    }

    private Jwt verifier(String token, String usage) {
        Jwt jwt = decodeur.decode(token);
        Session session = sessions.get(jwt.getClaimAsString("sid"));
        if (!usage.equals(jwt.getClaimAsString("usage")) || session == null
                || !session.expiration().isAfter(horloge.instant())
                || !jwt.getExpiresAt().isAfter(horloge.instant())) {
            throw new BadJwtException("Session invalide");
        }
        compte(jwt);
        return jwt;
    }

    private Compte compte(Jwt jwt) {
        return comptes.parId(Long.parseLong(jwt.getSubject()))
                .filter(Compte::actif)
                .filter(c -> c.role().name().equals(jwt.getClaimAsString("role")))
                .orElseThrow(() -> new BadJwtException("Compte indisponible"));
    }

    private Reponse emettre(Compte compte, String session) {
        Instant maintenant = horloge.instant();
        Jwt acces = signer(compte, session, "access", maintenant, ACCES);
        Jwt refresh = signer(compte, session, "refresh", maintenant, RENOUVELLEMENT);
        sessions.put(session, new Session(compte.id(), refresh.getId(), refresh.getExpiresAt()));
        return new Reponse(acces.getTokenValue(), refresh.getTokenValue(), ACCES.toSeconds(),
                compte.id(), compte.role().name());
    }

    private Jwt signer(Compte compte, String session, String usage, Instant maintenant, Duration duree) {
        var claims = JwtClaimsSet.builder()
                .issuer(EMETTEUR).subject(Long.toString(compte.id())).id(UUID.randomUUID().toString())
                .issuedAt(maintenant).expiresAt(maintenant.plus(duree))
                .claim("sid", session).claim("usage", usage).claim("role", compte.role().name()).build();
        return encodeur.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims));
    }
}
