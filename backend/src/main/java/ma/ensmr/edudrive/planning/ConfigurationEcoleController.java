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

    private final tools.jackson.databind.ObjectMapper json;

    ConfigurationEcoleController(JdbcClient jdbc, Planning planning, InscriptionService inscription,
                                 tools.jackson.databind.ObjectMapper json) {
        this.json = json;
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
                    @NotNull Boite boite, @PositiveOrZero int kilometrage,
                    @Size(max=60) String marque, @Size(max=60) String modele) {}
    record Type(@NotBlank @Size(max=50) String nom, @NotBlank @Size(max=20) String categorie,
                @NotEmpty Set<@NotNull Integer> durees) {}
    record Lieu(@NotBlank @Size(max=100) String nom, @Positive Integer capacite, @Size(max=250) String adresse) {}
    record Modele(@NotBlank @Size(max=80) String nom, @Min(1) @Max(100000) int minutes,
                  @Min(0) @Max(100) int examensBlancs, @Min(1) @Max(3650) int jours) {}
    record Identifiant(long id) {}
    record Delai(@NotNull @Min(0) @Max(365) Integer jours) {}
    record Ecole(@NotBlank @Size(max=120) String nom, @NotBlank @Size(max=250) String adresse,
                 @NotEmpty @Size(max=14) java.util.Map<@NotBlank @Size(max=32) String,
                    @NotBlank @Size(max=80) String> horaires) {}

    @org.springframework.beans.factory.annotation.Value("${edudrive.delai-jours}")
    private int defaut;

    @GetMapping("/delai-reservation")
    Delai delai() {
        return new Delai(planning.delaiReservation(defaut));
    }

    @PutMapping("/delai-reservation")
    Delai regler(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Delai d) {
        planning.verrouiller();
        int avant = delai().jours();
        jdbc.sql("""
                INSERT INTO parametre(cle,valeur) VALUES ('delai_reservation',to_jsonb(?::int))
                ON CONFLICT(cle) DO UPDATE SET valeur=excluded.valeur,effet=current_date
                """).param(d.jours()).update();
        planning.tracer(auteur(jwt),"DELAI_RESERVATION",0,avant+" vers "+d.jours()+" jours");
        return d;
    }

    @GetMapping("/ecole")
    java.util.Map<String,Object> ecole() {
        return jdbc.sql("SELECT id,nom,adresse,horaires::text AS horaires FROM auto_ecole ORDER BY id LIMIT 1")
                .query((rs,i) -> java.util.Map.<String,Object>of("id",rs.getLong(1),"nom",rs.getString(2),
                        "adresse",rs.getString(3),"horaires",json.readTree(rs.getString(4))))
                .optional().orElse(java.util.Map.of());
    }

    @PutMapping("/ecole")
    java.util.Map<String,Object> modifier(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Ecole e) {
        planning.verrouiller();
        String horaires = json.writeValueAsString(e.horaires());
        int modifie = jdbc.sql("""
                UPDATE auto_ecole SET nom=?,adresse=?,horaires=?::jsonb WHERE id=(SELECT min(id) FROM auto_ecole)
                """).params(e.nom().strip(),e.adresse().strip(),horaires).update();
        if (modifie==0) {
            jdbc.sql("INSERT INTO auto_ecole(nom,adresse,horaires) VALUES (?,?,?::jsonb)")
                    .params(e.nom().strip(),e.adresse().strip(),horaires).update();
        }
        var resultat = ecole();
        planning.tracer(auteur(jwt),"CONFIGURATION_ECOLE",(long)resultat.get("id"),"Identité et horaires");
        return resultat;
    }

    record Agent(@NotBlank @Size(max=90) String nom,
                 @NotNull @Size(max=20) Set<@NotBlank @Size(max=20) String> categories) {}

    @PutMapping("/personnel/{id}")
    void modifierAgent(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Agent agent) {
        planning.verrouiller();
        String role = jdbc.sql("SELECT role FROM utilisateur WHERE id=? AND role IN ('MONITEUR','SECRETAIRE')")
                .param(id).query(String.class).optional().orElseThrow(() -> ErreurApi.introuvable("id"));
        if (role.equals("MONITEUR") == agent.categories().isEmpty()) {
            throw ErreurApi.refus("HABILITATIONS_INVALIDES","Vérifiez les catégories du personnel.","categories");
        }
        agent.categories().forEach(this::verifierCategorie);
        if (role.equals("MONITEUR")) {
            var requises = jdbc.sql("""
                    SELECT categorie FROM eleve WHERE referent_id=? AND categorie IS NOT NULL
                    UNION SELECT v.categorie FROM reservation r JOIN vehicule v ON v.id=r.vehicule_id
                    WHERE r.moniteur_id=? AND r.statut IN ('CONFIRMEE','EN_COURS') AND v.categorie IS NOT NULL
                    """).params(id,id).query(String.class).list();
            if (!agent.categories().containsAll(requises)) {
                throw ErreurApi.conflit("AFFECTATION_ACTIVE","Réaffectez les élèves ou séances concernés.","categories");
            }
            jdbc.sql("DELETE FROM habilitation WHERE moniteur_id=?").param(id).update();
            agent.categories().forEach(c -> jdbc.sql("INSERT INTO habilitation(moniteur_id,categorie) VALUES (?,?)")
                    .params(id,c).update());
        }
        jdbc.sql("UPDATE utilisateur SET nom=? WHERE id=?").params(agent.nom().strip(),id).update();
        planning.tracer(auteur(jwt),"MODIFICATION_PERSONNEL",id,role);
    }

    @PutMapping("/vehicules/{id}")
    void modifierVehicule(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Vehicule v) {
        planning.verrouiller();
        verifierCategorie(v.categorie());
        int nombre = jdbc.sql("""
                UPDATE vehicule SET immatriculation=?,marque=?,modele=?,categorie=?,boite=?,kilometrage=?
                WHERE id=? AND coalesce(kilometrage,0)<=? AND
                ((categorie=? AND boite=?) OR NOT EXISTS (SELECT FROM reservation
                 WHERE vehicule_id=? AND statut IN ('CONFIRMEE','EN_COURS')))
                """).param(v.immatriculation().strip().toUpperCase(java.util.Locale.ROOT)).param(v.marque())
                .param(v.modele()).param(v.categorie()).param(v.boite().name()).param(v.kilometrage())
                .params(id,v.kilometrage(),v.categorie(),v.boite().name(),id).update();
        if (nombre==0) throw ErreurApi.conflit("VEHICULE_NON_MODIFIABLE","Vérifiez le véhicule, le compteur et les séances.","id");
        planning.tracer(auteur(jwt),"MODIFICATION_VEHICULE",id,v.categorie());
    }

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
    record Reparation(@Positive long signalementId,@NotBlank @Size(max=2000) String description) {}
    record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                    @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}

    @PutMapping("/lieux/{nom}/coordonnees")
    void situer(@AuthenticationPrincipal Jwt jwt,@PathVariable String nom,@Valid @RequestBody Position position) {
        if (jdbc.sql("UPDATE lieu SET latitude=?,longitude=? WHERE nom=?")
                .params(position.latitude(),position.longitude(),nom).update()!=1) throw ErreurApi.introuvable("nom");
        planning.tracer(auteur(jwt),"POSITION_LIEU",0,nom);
    }

    @GetMapping("/vehicules/{id}/reparations")
    List<java.util.Map<String,Object>> historique(@PathVariable long id) {
        return jdbc.sql("""
                SELECT r.id,r.signalement_id,r.description,r.effectuee_le,s.statut
                FROM reparation r JOIN signalement s ON s.id=r.signalement_id
                WHERE s.vehicule_id=? ORDER BY r.id DESC
                """).param(id).query().listOfRows();
    }

    @PostMapping("/vehicules/{id}/reparations")
    @ResponseStatus(HttpStatus.CREATED)
    Identifiant reparer(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Reparation r) {
        planning.verrouiller();
        long numero = jdbc.sql("""
                INSERT INTO reparation(signalement_id,auteur_id,description)
                SELECT id,?,? FROM signalement WHERE id=? AND vehicule_id=? RETURNING id
                """).params(auteur(jwt),r.description().strip(),r.signalementId(),id)
                .query(Long.class).optional().orElseThrow(() -> ErreurApi.introuvable("signalementId"));
        planning.tracer(auteur(jwt),"REPARATION",id,"Intervention "+numero);
        return new Identifiant(numero);
    }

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
                INSERT INTO vehicule (id,immatriculation,categorie,boite,kilometrage,disponible,marque,modele)
                VALUES (nextval('creation_vehicule'),?,?,?,?,true,?,?) RETURNING id
                """).params(v.immatriculation().strip().toUpperCase(java.util.Locale.ROOT),v.categorie(),
                v.boite().name(),v.kilometrage()).param(v.marque()).param(v.modele()).query(Long.class).single();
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
