package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.persistence.Indicateurs;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class StatistiquesController {
    private final Indicateurs indicateurs;
    private final Planning planning;

    StatistiquesController(Indicateurs indicateurs, Planning planning) {
        this.indicateurs = indicateurs;
        this.planning = planning;
    }

    record Detail(LocalDate debut, LocalDate fin, Indicateurs.Jour bilan,
                  List<Indicateurs.Activite> activite, List<Indicateurs.Ressource> occupation,
                  List<Indicateurs.Demande> demandes, List<Indicateurs.Niveau> niveaux,
                  List<Indicateurs.Resultats> examens) {}

    @GetMapping("/statistiques/detail")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    Detail detail(@AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate debut, @RequestParam LocalDate fin) {
        if (fin.isBefore(debut) || fin.equals(LocalDate.MAX) || debut.until(fin, java.time.temporal.ChronoUnit.DAYS) > 365) {
            throw ErreurApi.refus("PERIODE_INVALIDE", "Choisissez une période de 366 jours maximum.", "fin");
        }
        var limite = fin.plusDays(1);
        planning.tracer(Long.parseLong(jwt.getSubject()), "LECTURE_STATISTIQUES", 0, debut + " au " + fin);
        return new Detail(debut,fin,indicateurs.bilan(debut,limite),indicateurs.activite(debut,limite,null),
                indicateurs.occupation(debut.atStartOfDay(),limite.atStartOfDay()), indicateurs.demandes(debut,limite),
                indicateurs.niveaux(debut,limite), indicateurs.examens(debut,limite));
    }
}
