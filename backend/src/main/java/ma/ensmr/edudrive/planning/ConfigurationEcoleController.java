package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.InscriptionService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
@Transactional
@RequestMapping("/admin")
class ConfigurationEcoleController {
    private final JdbcClient jdbc;
    private final Planning planning;
    private final InscriptionService inscription;

    ConfigurationEcoleController(JdbcClient jdbc, Planning planning, InscriptionService inscription) {
        this.jdbc = jdbc;
        this.planning = planning;
        this.inscription = inscription;
    }

    enum Role { SECRETAIRE, MONITEUR }
    enum Boite { MANUELLE, AUTOMATIQUE }
    record Personnel(@NotBlank @Size(max=90) String nom, @NotBlank @Size(max=180) String contact,
                      @NotBlank @Size(max=72) String motDePasse, @NotNull Role role,
                      @NotNull @Size(max=20) Set<@NotBlank @Size(max=20) String> categories) {}
    record Vehicule(@NotBlank @Size(max=32) String immatriculation, @NotBlank @Size(max=20) String categorie,
                    @NotNull Boite boite, @PositiveOrZero int kilometrage) {}
    record Type(@NotBlank @Size(max=50) String nom, @NotBlank @Size(max=20) String categorie,
                @NotEmpty Set<@NotNull Integer> durees) {}
    record Lieu(@NotBlank @Size(max=100) String nom, @Positive Integer capacite, @Size(max=250) String adresse) {}
    record Modele(@NotBlank @Size(max=80) String nom, @Min(1) @Max(100000) int minutes,
                  @Min(0) @Max(100) int examensBlancs, @Min(1) @Max(3650) int jours) {}
    record Identifiant(long id) {}

    private long auteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    private void verifierCategorie(String categorie) {
        if (jdbc.sql("SELECT nom FROM categorie_permis WHERE nom=?").param(categorie).query(String.class).optional().isEmpty()) {
            throw ErreurApi.refus("CATEGORIE_INCONNUE","Ajoutez la catégorie de permis avant de l’utiliser.","categorie");
        }
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    void categorie(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Categorie c) {
        planning.verrouiller();
        String nom = c.nom().strip().toUpperCase(java.util.Locale.ROOT);
        jdbc.sql("INSERT INTO categorie_permis (nom) VALUES (?)").param(nom).update();
        planning.tracer(auteur(jwt),"CATEGORIE",0,nom);
    }

    record Categorie(@NotBlank @Size(max=20) String nom) {}

    @PostMapping("/personnel")
    @ResponseStatus(HttpStatus.CREATED)
    Identifiant personnel(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Personnel p) {
        planning.verrouiller();
        if ((p.role() == Role.MONITEUR) != !p.categories().isEmpty()) {
            throw ErreurApi.refus("HABILITATIONS_INVALIDES","Indiquez les catégories enseignées pour un moniteur.","categories");
        }
        p.categories().forEach(this::verifierCategorie);
        long id = jdbc.sql("""
                INSERT INTO utilisateur (contact,nom,role,actif,hachage) VALUES (?,?,?,true,?) RETURNING id
                """).params(InscriptionService.contact(p.contact()),p.nom().strip(),p.role().name(),
                inscription.hacher(p.motDePasse())).query(Long.class).single();
        if (p.role() == Role.MONITEUR) {
            jdbc.sql("INSERT INTO moniteur(id) VALUES (?)").param(id).update();
            p.categories().forEach(c -> jdbc.sql("INSERT INTO habilitation (moniteur_id,categorie) VALUES (?,?)")
                    .params(id,c).update());
        }
        planning.tracer(auteur(jwt),"CREATION_PERSONNEL",id,p.role().name());
        return new Identifiant(id);
    }

    @PostMapping("/vehicules")
    @ResponseStatus(HttpStatus.CREATED)
    Identifiant vehicule(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Vehicule v) {
        planning.verrouiller();
        verifierCategorie(v.categorie());
        long id = jdbc.sql("""
                INSERT INTO vehicule (id,immatriculation,categorie,boite,kilometrage,disponible)
                VALUES (nextval('creation_vehicule'),?,?,?,?,true) RETURNING id
                """).params(v.immatriculation().strip().toUpperCase(java.util.Locale.ROOT),v.categorie(),
                v.boite().name(),v.kilometrage()).query(Long.class).single();
        planning.tracer(auteur(jwt),"CREATION_VEHICULE",id,v.categorie());
        return new Identifiant(id);
    }

    @PostMapping("/lieux")
    @ResponseStatus(HttpStatus.CREATED)
    void lieu(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Lieu l) {
        planning.verrouiller();
        jdbc.sql("INSERT INTO lieu (nom,capacite,adresse) VALUES (?,?,?)")
                .param(l.nom().strip()).param(l.capacite()).param(l.adresse()).update();
        planning.tracer(auteur(jwt),"CREATION_LIEU",0,l.nom().strip());
    }

    @PostMapping("/types-lecon")
    @ResponseStatus(HttpStatus.CREATED)
    void type(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Type t) {
        planning.verrouiller();
        verifierCategorie(t.categorie());
        if (!List.of(30,60,90).containsAll(t.durees())) {
            throw ErreurApi.refus("DUREE_INVALIDE","Durées possibles de 30, 60 ou 90 minutes.","durees");
        }
        String nom = t.nom().strip();
        jdbc.sql("INSERT INTO type_lecon (nom,categorie) VALUES (?,?)").params(nom,t.categorie()).update();
        t.durees().forEach(d -> jdbc.sql("INSERT INTO duree_autorisee (type_lecon,minutes) VALUES (?,?)")
                .params(nom,d).update());
        planning.tracer(auteur(jwt),"CREATION_TYPE",0,nom);
    }

    @PostMapping("/forfaits/modeles")
    @ResponseStatus(HttpStatus.CREATED)
    Identifiant modele(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Modele m) {
        planning.verrouiller();
        long id = jdbc.sql("""
                INSERT INTO modele (id,nom,minutes,examens_blancs,jours,version)
                SELECT nextval('creation_modele'),?,?,?,?,coalesce(max(version),0)+1
                FROM modele WHERE nom=? RETURNING id
                """).params(m.nom().strip(),m.minutes(),m.examensBlancs(),m.jours(),m.nom().strip()).query(Long.class).single();
        planning.tracer(auteur(jwt),"CREATION_MODELE",id,m.nom().strip());
        return new Identifiant(id);
    }
}
