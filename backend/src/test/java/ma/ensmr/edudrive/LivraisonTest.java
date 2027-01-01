package ma.ensmr.edudrive;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.apache.commons.codec.binary.Base32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

import javax.crypto.spec.SecretKeySpec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker=true)
class LivraisonTest {
    @Container
    static final PostgreSQLContainer base = new PostgreSQLContainer("postgres:16-alpine");

    private static void pem(Path chemin, String type, byte[] contenu) throws Exception {
        Files.writeString(chemin,"-----BEGIN "+type+"-----\n"+Base64.getMimeEncoder().encodeToString(contenu)
                +"\n-----END "+type+"-----\n");
    }

    private static String code(String secret) throws Exception {
        var totp = new TimeBasedOneTimePasswordGenerator();
        var cle = new SecretKeySpec(new Base32().decode(secret),totp.getAlgorithm());
        return totp.generateOneTimePasswordString(cle, Instant.now());
    }

    @Test
    void remplacerLeSecondFacteurEtRedemarrer(@TempDir Path dossier) throws Exception {
        var generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        var paire = generateur.generateKeyPair();
        pem(dossier.resolve("privee.pem"),"PRIVATE KEY",paire.getPrivate().getEncoded());
        pem(dossier.resolve("publique.pem"),"PUBLIC KEY",paire.getPublic().getEncoded());
        String coffre = UUID.randomUUID().toString();
        String passe = UUID.randomUUID()+"A1!";
        String initial = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
        String secret = initial;
        for (int tour=0;tour<2;tour++) {
            try (var ctx = SpringApplication.run(EduDriveApplication.class,
                    "--spring.profiles.active=livraison","--server.port=0",
                    "--spring.datasource.url="+base.getJdbcUrl(),"--spring.datasource.username="+base.getUsername(),
                    "--spring.datasource.password="+base.getPassword(),"--edudrive.coffre="+coffre,
                    "--edudrive.jwt-privee="+dossier.resolve("privee.pem"),"--edudrive.jwt-publique="+dossier.resolve("publique.pem"),
                    "--edudrive.admin-contact=admin@ecole.invalid","--edudrive.admin-mot-de-passe="+passe,
                    "--edudrive.totp-secret="+(tour==0 ? initial : ""),
                    "--edudrive.page-recuperation=https://ecole.invalid/recuperation.html",
                    "--edudrive.expediteur=admin@ecole.invalid","--spring.mail.host=127.0.0.1",
                    "--spring.mail.username=local","--spring.mail.password="+UUID.randomUUID())) {
                var jdbc = ctx.getBean(JdbcClient.class);
                assertThat(jdbc.sql("SELECT count(*) FROM utilisateur").query(Integer.class).single()).isOne();
                assertThat(jdbc.sql("SELECT reference_coffre FROM second_facteur").query(String.class).single())
                        .doesNotContain(initial,secret);
                int port = ((ServletWebServerApplicationContext)ctx).getWebServer().getPort();
                var api = RestClient.create("http://127.0.0.1:"+port);
                var demande = Map.of("contact","admin@ecole.invalid","motDePasse",passe);
                var defi = api.post().uri("/auth/connexion").body(demande).retrieve().body(JsonNode.class);
                if (tour==1) {
                    assertThat(jdbc.sql("SELECT derniere_periode FROM second_facteur").query(Long.class).single()).isPositive();
                    // Simuler le passage à la période suivante sur la base éphémère.
                    jdbc.sql("UPDATE second_facteur SET derniere_periode=-1").update();
                }
                var reponse = api.post().uri("/auth/totp").body(Map.of("defiId",defi.path("defiId").asString(),
                        "code",code(secret))).retrieve().body(JsonNode.class);
                String jeton = reponse.path("accessToken").asString();
                assertThat(jeton).isNotBlank();
                if (tour==1) continue;
                var inscription = api.post().uri("/admin/totp/enrolement").headers(h -> h.setBearerAuth(jeton))
                        .body(Map.of("motDePasse",passe)).retrieve().body(JsonNode.class);
                secret = inscription.path("uri").asString().split("secret=")[1].split("&")[0];
                assertThat(secret).isNotEqualTo(initial);
                api.post().uri("/admin/totp/activation").headers(h -> h.setBearerAuth(jeton))
                        .body(Map.of("code",code(secret))).retrieve().toBodilessEntity();
                int statut = api.get().uri("/moi").headers(h -> h.setBearerAuth(jeton))
                        .exchange((req,res) -> res.getStatusCode().value());
                assertThat(statut).isEqualTo(401);
            }
        }
    }
}
