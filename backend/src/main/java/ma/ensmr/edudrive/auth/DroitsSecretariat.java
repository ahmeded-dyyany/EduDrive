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
    record Modification(@NotNull Boolean actif) {}
    record Etat(Droit droit, boolean actif) {}

    private final JdbcClient jdbc;
    private final Planning planning;

    DroitsSecretariat(JdbcClient jdbc, Planning planning) {
        this.jdbc = jdbc;
        this.planning = planning;
    }

    boolean autorise(Droit droit) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM permission_role WHERE role='SECRETAIRE' AND permission=?)")
                .param(droit.name()).query(Boolean.class).single();
    }

    @GetMapping("/admin/permissions/secretariat")
    List<Etat> lister() {
        return java.util.Arrays.stream(Droit.values()).map(d -> new Etat(d,autorise(d))).toList();
    }

    @PutMapping("/admin/permissions/secretariat/{droit}")
    @Transactional
    Etat changer(@AuthenticationPrincipal Jwt jwt, @PathVariable Droit droit, @Valid @RequestBody Modification modification) {
        planning.verrouiller();
        if (modification.actif()) {
            jdbc.sql("INSERT INTO permission_role(role,permission) VALUES ('SECRETAIRE',?) ON CONFLICT DO NOTHING")
                    .param(droit.name()).update();
        } else {
            jdbc.sql("DELETE FROM permission_role WHERE role='SECRETAIRE' AND permission=?").param(droit.name()).update();
        }
        planning.tracer(Long.parseLong(jwt.getSubject()),"PERMISSION_SECRETARIAT",0,droit + " " + modification.actif());
        return new Etat(droit, modification.actif());
    }
}
