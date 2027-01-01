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

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Utilisateur u where u.id=:id")
    Optional<Utilisateur> verrouiller(long id);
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
    @Profile("!livraison")
    ApplicationRunner initialiserDemo(PasswordEncoder encoder,
            @Value("${EDUDRIVE_DEMO_PASSWORD:}") String motDePasse) {
        return args -> {
            if (!motDePasse.isBlank()) {
                jdbc.sql("UPDATE utilisateur SET hachage = ? WHERE hachage = '!' AND contact LIKE '%@demo.test'")
                        .param(encoder.encode(motDePasse)).update();
            }
        };
    }

    public java.util.List<Long> actifs(Compte.Role role) {
        return jdbc.sql("SELECT id FROM utilisateur WHERE actif AND role = ? ORDER BY id")
                .param(role.name()).query(Long.class).list();
    }

    public Optional<Compte> parGoogle(String sujet) {
        return jdbc.sql("SELECT utilisateur_id FROM identite_externe WHERE fournisseur = 'GOOGLE' AND sujet = ?")
                .param(sujet).query(Long.class).optional().flatMap(this::parId);
    }

    @Transactional
    public void lierGoogle(long id, String sujet) {
        int insere = jdbc.sql("""
                INSERT INTO identite_externe (utilisateur_id, fournisseur, sujet)
                VALUES (?, 'GOOGLE', ?) ON CONFLICT DO NOTHING
                """).params(id, sujet).update();
        if (insere == 0 && parGoogle(sujet).filter(c -> c.id() == id).isEmpty()) {
            throw ErreurApi.conflit("GOOGLE_DEJA_LIE", "Une liaison Google existe déjà.", null);
        }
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

    private Utilisateur verrouiller(long id) {
        ContexteAudit.transmettre(jdbc);
        return utilisateurs.verrouiller(id).orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    @Transactional
    public void activer(long id) {
        var utilisateur = verrouiller(id);
        if (utilisateur.suspendu) throw ErreurApi.interdit();
        utilisateur.actif = true;
    }

    @Transactional
    public void suspendre(long id) {
        var utilisateur = verrouiller(id);
        if (!utilisateur.actif) throw ErreurApi.conflit("COMPTE_INACTIF", "Ce compte est déjà inactif.", "id");
        utilisateur.actif = false;
        utilisateur.suspendu = true;
    }

    @Transactional
    public void reactiver(long id) {
        var utilisateur = verrouiller(id);
        if (!utilisateur.suspendu) throw ErreurApi.conflit("COMPTE_NON_SUSPENDU", "Ce compte n’est pas suspendu.", "id");
        utilisateur.actif = true;
        utilisateur.suspendu = false;
    }

    @Transactional
    public void changerMotDePasse(long id, String hachage) {
        utilisateurs.findById(id).orElseThrow().hachage = hachage;
    }
}
