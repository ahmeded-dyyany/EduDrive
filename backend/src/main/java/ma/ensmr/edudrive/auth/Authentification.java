package ma.ensmr.edudrive.auth;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import ma.ensmr.edudrive.api.ErreurApi;
import org.apache.commons.codec.binary.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.security.InvalidKeyException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@Profile("p1")
public class Authentification {
    private final Comptes comptes;
    private final LimitesAuth limites;
    private final PasswordEncoder encoder;
    private final Jetons jetons;
    private final Clock horloge;
    private final String hachageFactice;
    private final TimeBasedOneTimePasswordGenerator totp = new TimeBasedOneTimePasswordGenerator();
    private final SecretKey cle;
    private final Map<String, Defi> defis = new HashMap<>();
    private final Map<Long,Long> dernierCodeUtilise = new HashMap<>();
    private final Facteurs facteurs;
    private final ma.ensmr.edudrive.planning.Planning planning;

    record Defi(Compte compte, Instant expiration, int essais) {}
    record Verification(String defiId, String etape, int expiresIn) {}

    Authentification(Comptes comptes, PasswordEncoder encoder, Jetons jetons, Clock horloge,
                     LimitesAuth limites, @Value("${edudrive.totp-secret}") String secret,
                     java.util.Optional<Facteurs> facteurs, org.springframework.core.env.Environment environnement,
                     ma.ensmr.edudrive.planning.Planning planning) {
        this.planning = planning;
        this.facteurs = environnement.matchesProfiles("livraison") ? facteurs.orElseThrow() : null;
        this.limites = limites;
        this.comptes = comptes;
        this.encoder = encoder;
        this.jetons = jetons;
        this.horloge = horloge;
        this.hachageFactice = encoder.encode(UUID.randomUUID().toString());
        byte[] octets = new Base32().decode(secret);
        this.cle = octets.length < 20 ? null : new SecretKeySpec(octets, totp.getAlgorithm());
    }

    Object connecter(String contact, String motDePasse) {
        String identifiant = InscriptionService.contact(contact);
        Compte compte = comptes.parContact(identifiant).orElse(null);
        try {
            verifierMotDePasse(compte, identifiant, motDePasse);
        } catch (ErreurApi e) {
            if (facteurs!=null && compte!=null) planning.tracer(0,"ECHEC_CONNEXION",compte.id(),"Accès refusé");
            throw e;
        }
        return terminer(compte);
    }

    public void confirmer(long id, String motDePasse) {
        verifierMotDePasse(comptes.parId(id).orElseThrow(ErreurApi::authentification),
                Long.toString(id), motDePasse);
    }

    private void verifierMotDePasse(Compte compte, String identifiant, String motDePasse) {
        limites.compter(LimitesAuth.Action.CONNEXION, identifiant);
        if (motDePasse.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw ErreurApi.authentification();
        }
        String hachage = compte == null ? hachageFactice : compte.motDePasseHache();
        if (!encoder.matches(motDePasse, hachage) || compte == null || !compte.actif()) {
            throw ErreurApi.authentification();
        }
        limites.succes(LimitesAuth.Action.CONNEXION, identifiant);
    }

    Object terminer(Compte compte) {
        if (!compte.actif()) throw ErreurApi.authentification();
        if (compte.role() != Compte.Role.ADMINISTRATEUR) {
            return jetons.ouvrir(compte);
        }
        if (facteurs == null && cle == null) {
            throw new ErreurApi(HttpStatus.SERVICE_UNAVAILABLE, "TOTP_NON_CONFIGURE",
                    "Le second facteur administrateur doit être configuré.", null);
        }
        return creerDefi(compte);
    }

    private synchronized Verification creerDefi(Compte compte) {
        Instant maintenant = horloge.instant();
        defis.values().removeIf(d -> !d.expiration().isAfter(maintenant));
        String id = UUID.randomUUID().toString();
        defis.put(id, new Defi(compte, maintenant.plusSeconds(120), 0));
        return new Verification(id, "TOTP", 120);
    }

    synchronized Jetons.Reponse verifier(String id, String code) {
        Defi defi = defis.remove(id);
        Instant maintenant = horloge.instant();
        if (defi == null || !defi.expiration().isAfter(maintenant)) {
            throw ErreurApi.authentification();
        }
        String compteId = Long.toString(defi.compte().id());
        limites.compter(LimitesAuth.Action.SECOND_FACTEUR, compteId);
        long periode = maintenant.getEpochSecond() / totp.getTimeStep().toSeconds();
        try {
            long utilisateur = defi.compte().id();
            boolean valide = facteurs != null ? facteurs.verifier(utilisateur,code,false)
                    : periode > dernierCodeUtilise.getOrDefault(utilisateur,-1L)
                    && totp.validateOneTimePassword(cle, maintenant, code);
            if (!valide) {
                if (facteurs!=null) planning.tracer(0,"ECHEC_TOTP",utilisateur,"Second facteur refusé");
                if (defi.essais() < 2) {
                    defis.put(id, new Defi(defi.compte(), defi.expiration(), defi.essais() + 1));
                }
                throw ErreurApi.authentification();
            }
            if (facteurs == null) dernierCodeUtilise.put(utilisateur,periode);
            limites.succes(LimitesAuth.Action.SECOND_FACTEUR, compteId);
            return jetons.ouvrir(defi.compte());
        } catch (InvalidKeyException e) {
            throw new IllegalStateException("Configuration TOTP invalide", e);
        }
    }
}
