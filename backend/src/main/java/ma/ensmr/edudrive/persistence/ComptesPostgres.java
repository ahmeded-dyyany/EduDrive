package ma.ensmr.edudrive.persistence;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import ma.ensmr.edudrive.auth.Comptes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Profile("postgres")
interface Utilisateurs extends JpaRepository<Utilisateur, Long> {
    Optional<Utilisateur> findByContact(String contact);
}

@Repository
@Profile("postgres")
class ComptesPostgres implements Comptes {
    private final Utilisateurs utilisateurs;
    private final JdbcClient jdbc;

    ComptesPostgres(Utilisateurs utilisateurs, JdbcClient jdbc) {
        this.utilisateurs = utilisateurs;
        this.jdbc = jdbc;
    }

    @Bean
    ApplicationRunner initialiserDemo(PasswordEncoder encoder,
            @Value("${EDUDRIVE_DEMO_PASSWORD:}") String motDePasse) {
        return args -> {
            if (!motDePasse.isBlank()) {
                jdbc.sql("UPDATE utilisateur SET hachage = ? WHERE hachage = '!' AND contact LIKE '%@demo.test'")
                        .param(encoder.encode(motDePasse)).update();
            }
        };
    }

    public Optional<Compte> parContact(String contact) {
        return utilisateurs.findByContact(contact).map(Utilisateur::compte);
    }

    public Optional<Compte> parId(long id) {
        return utilisateurs.findById(id).map(Utilisateur::compte);
    }

    @Transactional
    public Compte inscrireEleve(String contact, String nom, String hachage) {
        var u = new Utilisateur();
        u.contact = contact;
        u.nom = nom;
        u.hachage = hachage;
        u.role = Compte.Role.ELEVE;
        try {
            utilisateurs.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {
            if (e.getMostSpecificCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                throw ErreurApi.conflit("CONTACT_EXISTANT", "Ce contact est déjà utilisé.", "contact");
            }
            throw e;
        }
        jdbc.sql("INSERT INTO eleve(id) VALUES (?)").param(u.id).update();
        return u.compte();
    }

    @Transactional
    public void activer(long id) {
        utilisateurs.findById(id).orElseThrow().actif = true;
    }

    @Transactional
    public void changerMotDePasse(long id, String hachage) {
        utilisateurs.findById(id).orElseThrow().hachage = hachage;
    }
}
