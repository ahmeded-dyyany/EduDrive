package ma.ensmr.edudrive.auth;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import ma.ensmr.edudrive.api.ErreurApi;
import org.apache.commons.codec.binary.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.security.InvalidKeyException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;

@Service
@Profile("postgres")
class Facteurs {
    private final JdbcClient jdbc;
    private final String coffre;
    private final String initial;
    private final org.springframework.core.env.Environment environnement;
    private final Clock horloge;
    private final SecureRandom hasard = new SecureRandom();
    private final TimeBasedOneTimePasswordGenerator totp = new TimeBasedOneTimePasswordGenerator();

    Facteurs(JdbcClient jdbc, Clock horloge, @Value("${edudrive.totp-secret}") String initial,
             @Value("${edudrive.coffre:}") String coffre, org.springframework.core.env.Environment environnement) {
        this.environnement = environnement;
        this.jdbc = jdbc;
        this.horloge = horloge;
        this.initial = initial;
        this.coffre = coffre;
    }

    private String chiffrer(long id, String secret) {
        byte[] sel = new byte[16];
        hasard.nextBytes(sel);
        String hex = HexFormat.of().formatHex(sel);
        return hex + "." + Encryptors.delux(coffre, hex).encrypt(id + ":" + secret);
    }

    private String lire(long id, String valeur) {
        String sel = valeur.substring(0,32);
        String contenu = Encryptors.delux(coffre,sel).decrypt(valeur.substring(33));
        if (!contenu.startsWith(id + ":")) throw ErreurApi.authentification();
        return contenu.substring(contenu.indexOf(':') + 1);
    }

    @Transactional
    public void initialiser() {
        if (coffre.length() < 32 || coffre.equals(initial)) {
            throw new IllegalStateException("Configurer EDUDRIVE_COFFRE avec une clé indépendante de 32 caractères minimum.");
        }
        var administrateurs = jdbc.sql("SELECT id FROM utilisateur WHERE role='ADMINISTRATEUR' ORDER BY id")
                .query(Long.class).list();
        var utilises = new java.util.HashSet<String>();
        for (long id : administrateurs) {
            var existant = jdbc.sql("SELECT reference_coffre FROM second_facteur WHERE utilisateur_id=?")
                    .param(id).query(String.class).optional();
            String secret = existant.map(valeur -> lire(id,valeur)).orElseGet(() ->
                    environnement.getProperty("EDUDRIVE_TOTP_"+id,id==administrateurs.getFirst() ? initial : ""));
            var base32 = new Base32();
            String normalise = base32.encodeToString(base32.decode(secret));
            if (base32.decode(secret).length<20 || !utilises.add(normalise) || coffre.equals(secret)) {
                throw new IllegalStateException("Configurer un secret TOTP distinct pour le compte "+id);
            }
            if (existant.isEmpty()) {
                jdbc.sql("INSERT INTO second_facteur(utilisateur_id,reference_coffre,active_le) VALUES (?,?,now())")
                        .params(id,chiffrer(id,normalise)).update();
            }
        }
    }

    record Inscription(String uri, int expiresIn) {}

    @Transactional
    public Inscription preparer(long id) {
        if (coffre.length() < 32) throw ErreurApi.refus("COFFRE_ABSENT","Configurez le coffre TOTP.",null);
        byte[] octets = new byte[20];
        hasard.nextBytes(octets);
        String secret = new Base32().encodeToString(octets);
        if (jdbc.sql("""
                UPDATE second_facteur SET nouvelle_cle=?, expiration=now()+interval '5 minutes'
                WHERE utilisateur_id=?
                """).params(chiffrer(id,secret),id).update()!=1) throw ErreurApi.authentification();
        return new Inscription("otpauth://totp/EduDrive:" + id + "?secret=" + secret + "&issuer=EduDrive",300);
    }

    @Transactional
    public boolean verifier(long id, String code, boolean activation) {
        var ligne = jdbc.sql("""
                SELECT reference_coffre, nouvelle_cle, expiration>now() AS valide, derniere_periode
                FROM second_facteur WHERE utilisateur_id=? FOR UPDATE
                """).param(id).query().listOfRows().stream().findFirst();
        if (ligne.isEmpty() || (activation && !Boolean.TRUE.equals(ligne.get().get("valide")))) return false;
        var maintenant = horloge.instant();
        long periode = maintenant.getEpochSecond()/totp.getTimeStep().toSeconds();
        if (!activation && periode <= (long)ligne.get().get("derniere_periode")) return false;
        String secret = lire(id,(String)ligne.get().get(activation ? "nouvelle_cle" : "reference_coffre"));
        var cle = new SecretKeySpec(new Base32().decode(secret),totp.getAlgorithm());
        try {
            if (!totp.validateOneTimePassword(cle,maintenant,code)) return false;
        } catch (InvalidKeyException ex) {
            throw new IllegalStateException("Clé TOTP incorrecte",ex);
        }
        if (activation) {
            jdbc.sql("""
                    UPDATE second_facteur SET reference_coffre=nouvelle_cle,nouvelle_cle=NULL,
                        expiration=NULL,active_le=now() WHERE utilisateur_id=?
                    """).param(id).update();
        }
        jdbc.sql("UPDATE second_facteur SET derniere_periode=? WHERE utilisateur_id=?").params(periode,id).update();
        return true;
    }
}
