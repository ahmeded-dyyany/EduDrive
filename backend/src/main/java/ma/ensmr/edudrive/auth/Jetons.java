package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final SessionsPostgres stockage;
    private final Map<String, Session> sessions = new HashMap<>();

    private record Session(long compteId, String idRenouvellement, Instant expiration) {}

    record Reponse(String accessToken, String refreshToken, long expiresIn, long id, String role) {}

    Jetons(Clock horloge, Comptes comptes, java.util.Optional<SessionsPostgres> stockage,
           @org.springframework.beans.factory.annotation.Value("${edudrive.jwt-privee:}") String privee,
           @org.springframework.beans.factory.annotation.Value("${edudrive.jwt-publique:}") String publique)
            throws GeneralSecurityException, java.io.IOException {
        this.stockage = stockage.orElse(null);
        this.horloge = horloge;
        this.comptes = comptes;
        var paire = chargerCles(privee, publique);
        var clePublique = (RSAPublicKey) paire.getPublic();
        encodeur = NimbusJwtEncoder.withKeyPair(clePublique, (RSAPrivateKey) paire.getPrivate()).build();
        var nimbus = NimbusJwtDecoder.withPublicKey(clePublique).build();
        nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMETTEUR));
        decodeur = nimbus;
    }

    private java.security.KeyPair chargerCles(String privee, String publique)
            throws GeneralSecurityException, java.io.IOException {
        if (privee.isBlank() && publique.isBlank()) {
            var generateur = KeyPairGenerator.getInstance("RSA");
            generateur.initialize(2048);
            return generateur.generateKeyPair();
        }
        try (var fichierPrive = java.nio.file.Files.newInputStream(java.nio.file.Path.of(privee));
             var fichierPublic = java.nio.file.Files.newInputStream(java.nio.file.Path.of(publique))) {
            var cle = org.springframework.security.converter.RsaKeyConverters.pkcs8().convert(fichierPrive);
            var pub = org.springframework.security.converter.RsaKeyConverters.x509().convert(fichierPublic);
            if (cle == null || pub == null || !cle.getModulus().equals(pub.getModulus())
                    || pub.getModulus().bitLength() < 2048) throw new GeneralSecurityException("Clés JWT invalides");
            return new java.security.KeyPair(pub, cle);
        }
    }

    @Transactional
    synchronized Reponse ouvrir(Compte compte) {
        // Une réinitialisation peut avoir eu lieu pendant la vérification du mot de passe.
        if (!comptes.parId(compte.id()).filter(compte::equals).isPresent()) {
            throw ErreurApi.authentification();
        }
        sessions.values().removeIf(s -> !s.expiration().isAfter(horloge.instant()));
        return emettre(compte, UUID.randomUUID().toString(), null);
    }

    @Transactional
    synchronized Reponse renouveler(String token) {
        try {
            Jwt jwt = verifier(token, "refresh");
            String session = jwt.getClaimAsString("sid");
            if (stockage == null && !sessions.get(session).idRenouvellement().equals(jwt.getId())) {
                throw ErreurApi.authentification();
            }
            return emettre(compte(jwt), session, jwt.getId());
        } catch (JwtException e) {
            throw ErreurApi.authentification();
        }
    }

    synchronized void fermer(Jwt jwt) {
        if (stockage != null) stockage.fermer(jwt.getClaimAsString("sid"));
        else sessions.remove(jwt.getClaimAsString("sid"));
    }

    @Transactional
    synchronized void suspendre(long id) {
        comptes.suspendre(id);
        revoquer(id);
    }

    synchronized void revoquer(long compteId) {
        if (stockage != null) stockage.revoquer(compteId);
        else sessions.values().removeIf(s -> s.compteId() == compteId);
    }

    synchronized Jwt verifierAcces(String token) {
        return verifier(token, "access");
    }

    private Jwt verifier(String token, String usage) {
        Jwt jwt = decodeur.decode(token);
        String sid = jwt.getClaimAsString("sid");
        long id = Long.parseLong(jwt.getSubject());
        var maintenant = horloge.instant();
        var session = sessions.get(sid);
        boolean active = stockage != null ? stockage.active(sid, id, maintenant)
                : session != null && session.compteId() == id && session.expiration().isAfter(maintenant);
        if (!usage.equals(jwt.getClaimAsString("usage")) || !active || !jwt.getExpiresAt().isAfter(maintenant)) {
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

    private Reponse emettre(Compte compte, String session, String ancien) {
        Instant maintenant = horloge.instant();
        Jwt acces = signer(compte, session, "access", maintenant, ACCES);
        Jwt refresh = signer(compte, session, "refresh", maintenant, RENOUVELLEMENT);
        if (stockage == null) sessions.put(session, new Session(compte.id(), refresh.getId(), refresh.getExpiresAt()));
        else if (ancien == null) stockage.ouvrir(session, compte.id(), refresh.getId(), refresh.getExpiresAt());
        else stockage.renouveler(session, ancien, refresh.getId(), refresh.getExpiresAt());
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
