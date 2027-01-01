package ma.ensmr.edudrive.auth;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class DroitsSecretariat {
    enum Droit {
        AJUSTER_HEURES, DEROGATION, ANNONCE, ARBITRAGE, ANNULATION_EXCEPTIONNELLE,
        DOSSIERS, EXAMENS, PUBLICATION, FORFAITS
    }
    enum Capacite {
        RESERVATION(Compte.Role.ELEVE), ANNULATION(Compte.Role.ELEVE), QCM(Compte.Role.ELEVE),
        EVALUATION(Compte.Role.MONITEUR), SEANCE(Compte.Role.MONITEUR), DISPONIBILITES(Compte.Role.MONITEUR),
        STATISTIQUES(Compte.Role.ADMINISTRATEUR), FLOTTE(Compte.Role.ADMINISTRATEUR),
        GESTION_QCM(Compte.Role.ADMINISTRATEUR);

        final Compte.Role role;
        Capacite(Compte.Role role) { this.role = role; }
    }

    record Modification(@NotNull Boolean actif) {}
    record Permission(Compte.Role role, Capacite droit, boolean actif) {}
    record Etat(Droit droit, boolean actif) {}

    private final JdbcClient jdbc;
    private final Planning planning;
    private final ma.ensmr.edudrive.persistence.Permissions permissions;

    DroitsSecretariat(JdbcClient jdbc, Planning planning, ma.ensmr.edudrive.persistence.Permissions permissions) {
        this.permissions = permissions;
        this.jdbc = jdbc;
        this.planning = planning;
    }

    boolean autorise(Compte.Role role, String droit) {
        return permissions.autorise(role.name(),droit);
    }

    record Horaires(@NotNull java.time.LocalTime debut, @NotNull java.time.LocalTime fin) {}
    record Plage(Compte.Role role, java.time.LocalTime debut, java.time.LocalTime fin) {}

    @GetMapping("/admin/horaires-connexion")
    List<Plage> horaires() {
        return jdbc.sql("SELECT role,debut,fin FROM horaires_connexion ORDER BY role").query(Plage.class).list();
    }

    @PutMapping("/admin/horaires-connexion/{role}")
    @Transactional
    void definir(@AuthenticationPrincipal Jwt jwt, @PathVariable Compte.Role role,
                 @Valid @RequestBody Horaires plage) {
        if (!plage.debut().isBefore(plage.fin())) {
            throw ma.ensmr.edudrive.api.ErreurApi.refus("HORAIRES_INVALIDES","La fin doit suivre le début.","fin");
        }
        planning.verrouiller();
        jdbc.sql("""
                INSERT INTO horaires_connexion(role,debut,fin) VALUES (?,?,?)
                ON CONFLICT(role) DO UPDATE SET debut=excluded.debut,fin=excluded.fin
                """).params(role.name(),plage.debut(),plage.fin()).update();
        planning.tracer(Long.parseLong(jwt.getSubject()),"HORAIRES_CONNEXION",0,role+" "+plage.debut()+" à "+plage.fin());
    }

    @DeleteMapping("/admin/horaires-connexion/{role}")
    @Transactional
    void retirer(@AuthenticationPrincipal Jwt jwt, @PathVariable Compte.Role role) {
        planning.verrouiller();
        if (jdbc.sql("DELETE FROM horaires_connexion WHERE role=?").param(role.name()).update()>0) {
            planning.tracer(Long.parseLong(jwt.getSubject()),"RETRAIT_HORAIRES_CONNEXION",0,role.name());
        }
    }

    @GetMapping("/admin/permissions/roles")
    List<Permission> permissions() {
        return java.util.Arrays.stream(Capacite.values())
                .map(c -> new Permission(c.role,c,autorise(c.role,c.name()))).toList();
    }

    @PutMapping("/admin/permissions/roles/{droit}")
    @Transactional
    Permission changer(@AuthenticationPrincipal Jwt jwt, @PathVariable Capacite droit,
                       @Valid @RequestBody Modification modification) {
        appliquer(jwt,droit.role,droit.name(),modification.actif());
        return new Permission(droit.role,droit,modification.actif());
    }

    @GetMapping("/admin/permissions/secretariat")
    List<Etat> lister() {
        return java.util.Arrays.stream(Droit.values()).map(d -> new Etat(d,autorise(Compte.Role.SECRETAIRE,d.name()))).toList();
    }

    @PutMapping("/admin/permissions/secretariat/{droit}")
    @Transactional
    Etat changer(@AuthenticationPrincipal Jwt jwt, @PathVariable Droit droit, @Valid @RequestBody Modification modification) {
        appliquer(jwt,Compte.Role.SECRETAIRE,droit.name(),modification.actif());
        return new Etat(droit, modification.actif());
    }

    private void appliquer(Jwt jwt, Compte.Role role, String droit, boolean actif) {
        planning.verrouiller();
        boolean avant = autorise(role,droit);
        if (avant==actif) return;
        if (actif) permissions.associer(role.name(),droit);
        else permissions.retirer(role.name(),droit);
        planning.tracer(Long.parseLong(jwt.getSubject()), role==Compte.Role.SECRETAIRE
                ? "PERMISSION_SECRETARIAT" : "PERMISSION_ROLE",0,role+" "+droit+" "+avant+" vers "+actif);
    }
}
