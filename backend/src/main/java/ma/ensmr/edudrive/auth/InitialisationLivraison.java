package ma.ensmr.edudrive.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("livraison")
class InitialisationLivraison implements ApplicationRunner {
    private final JdbcClient jdbc;
    private final InscriptionService inscription;
    private final String contact;
    private final String motDePasse;
    private final String secret;
    private final String url;

    InitialisationLivraison(JdbcClient jdbc, InscriptionService inscription,
                            @Value("${edudrive.admin-contact:}") String contact,
                            @Value("${edudrive.admin-mot-de-passe:}") String motDePasse,
                            @Value("${edudrive.totp-secret}") String secret,
                            @Value("${edudrive.page-recuperation}") String url) {
        this.jdbc = jdbc;
        this.inscription = inscription;
        this.contact = contact;
        this.motDePasse = motDePasse;
        this.secret = secret;
        this.url = url;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (new org.apache.commons.codec.binary.Base32().decode(secret).length < 20 || !url.startsWith("https://")) {
            throw new IllegalStateException("Configurer le TOTP et l’URL HTTPS de récupération.");
        }
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM utilisateur WHERE contact LIKE '%@demo.test')")
                .query(Boolean.class).single()) {
            throw new IllegalStateException("Utiliser une base dédiée sans comptes de démonstration.");
        }
        jdbc.sql("SELECT pg_advisory_xact_lock(31001)").query().listOfRows();
        if (jdbc.sql("SELECT EXISTS (SELECT 1 FROM utilisateur WHERE role = 'ADMINISTRATEUR')")
                .query(Boolean.class).single()) return;
        if (contact.isBlank() || motDePasse.isBlank()) {
            throw new IllegalStateException("Configurer le premier administrateur au premier démarrage.");
        }
        jdbc.sql("""
                INSERT INTO utilisateur (contact,nom,role,actif,hachage)
                VALUES (?,'Administration','ADMINISTRATEUR',true,?)
                """).params(InscriptionService.contact(contact), inscription.hacher(motDePasse)).update();
    }
}
