package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

import static ma.ensmr.edudrive.planning.Planning.*;

@RestController
@Profile("p1")
@SecurityRequirement(name = "bearerAuth")
@Transactional
class EpreuvesController {
    private final Planning planning;
    private final PreparationService preparation;
    private final Clock horloge;

    EpreuvesController(Planning planning, PreparationService preparation, Clock horloge,
                       @Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.preparation = preparation;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    record Bilan(@NotNull @Min(0) Integer fautes, @NotBlank @Size(max=1000) String observations, @NotNull Boolean reussi) {}
    record Session(@NotNull LocalDateTime debut, @NotBlank @Size(max=100) String lieu, @Min(1) @Max(500) int capacite) {}
    record Verdict(@NotNull Boolean admis) {}

    @GetMapping("/moi/conduite")
    List<Blanc> bilans(@AuthenticationPrincipal Jwt jwt) {
        return planning.bilans(Long.parseLong(jwt.getSubject()));
    }

    @PostMapping("/lecons/{id}/examen-blanc")
    @ResponseStatus(HttpStatus.CREATED)
    Blanc noter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Bilan d) {
        planning.verrouiller();
        var l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (l.creneau().moniteurId()!=Long.parseLong(jwt.getSubject())) throw ErreurApi.interdit();
        if (l.statut()!=Statut.TERMINEE || d.fautes()>0 && d.reussi()) {
            throw ErreurApi.refus("BILAN_INVALIDE","Vérifiez la fin de séance et les fautes éliminatoires.",null);
        }
        var precedents = planning.bilans(l.eleveId());
        if (precedents.size()>=planning.forfait(l.eleveId()).orElseThrow().examensBlancs()
                || precedents.stream().anyMatch(b -> b.leconId()==id)) {
            throw ErreurApi.conflit("EXAMEN_INDISPONIBLE","Vérifiez le forfait et les bilans existants.","id");
        }
        var b = new Blanc(id,l.eleveId(),d.fautes(),d.observations(),d.reussi());
        planning.bilan(b);
        planning.notifier(l.eleveId(),id,"Résultat de conduite disponible.");
        return b;
    }

    @PostMapping("/admin/preparation")
    PreparationService.Bareme regler(@RequestBody PreparationService.Bareme b) { return preparation.regler(b); }

    @GetMapping("/moi/preparation")
    PreparationService.Score score(@AuthenticationPrincipal Jwt jwt) {
        return preparation.calculer(Long.parseLong(jwt.getSubject()));
    }

    @GetMapping("/moniteur/eleves")
    List<PreparationService.Score> eleves(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        planning.tracer(id,"LECTURE_ELEVES",id,"Suivi pédagogique");
        return planning.lecons().stream().filter(l -> l.creneau().moniteurId()==id && l.statut()!=Statut.ANNULEE)
                .map(Lecon::eleveId).distinct().map(preparation::calculer).toList();
    }

    @GetMapping("/candidats")
    List<PreparationService.Score> candidats() {
        return planning.forfaits().stream().map(f -> preparation.calculer(f.eleveId()))
                .filter(PreparationService.Score::eligible).toList();
    }

    @GetMapping("/examens")
    List<Epreuve> examens() { return planning.examens(); }

    @PostMapping("/examens")
    @ResponseStatus(HttpStatus.CREATED)
    Epreuve planifier(@Valid @RequestBody Session s) {
        planning.verrouiller();
        if (!s.debut().isAfter(LocalDateTime.now(horloge))) throw ErreurApi.refus("DATE_PASSEE","Session future requise.","debut");
        if (examens().stream().anyMatch(e -> e.debut().equals(s.debut()) && e.lieu().equalsIgnoreCase(s.lieu().strip()))) {
            throw ErreurApi.conflit("SESSION_EXISTANTE","Lieu déjà réservé.","lieu");
        }
        return new Epreuve(planning.planifier(s.debut(),s.lieu().strip(),s.capacite()),s.debut(),s.lieu().strip(),s.capacite());
    }

    private Epreuve examen(long id) {
        return examens().stream().filter(e -> e.id()==id).findFirst().orElseThrow(() -> ErreurApi.introuvable("id"));
    }

    @GetMapping("/examens/{id}/candidats")
    List<Candidat> inscrits(@PathVariable long id) {
        examen(id);
        return planning.candidats().stream().filter(c -> c.examenId()==id).toList();
    }

    @PostMapping("/examens/{id}/candidats/{eleve}")
    @ResponseStatus(HttpStatus.CREATED)
    Candidat inscrire(@PathVariable long id, @PathVariable long eleve) {
        planning.verrouiller();
        var e = examen(id);
        if (!e.debut().isAfter(LocalDateTime.now(horloge)) || inscrits(id).size()>=e.capacite()
                || planning.candidats().stream().anyMatch(c -> c.eleveId()==eleve && c.resultat().equals("INSCRIT"))) {
            throw ErreurApi.conflit("INSCRIPTION_IMPOSSIBLE","Vérifiez les places, la date et les inscriptions en cours.","id");
        }
        if (planning.forfait(eleve).isEmpty() || !preparation.calculer(eleve).eligible()) {
            throw ErreurApi.refus("SEUIL_NON_ATTEINT","Score de préparation insuffisant.","eleve");
        }
        planning.inscrire(id,eleve);
        planning.alerter(eleve,"CONVOCATION-"+id,"Convocation à l’examen du "+e.debut()+" à "+e.lieu());
        return new Candidat(id,eleve,"INSCRIT");
    }

    @PostMapping("/examens/{id}/candidats/{eleve}/resultat")
    Candidat publier(@PathVariable long id, @PathVariable long eleve, @Valid @RequestBody Verdict v) {
        planning.verrouiller();
        if (examen(id).debut().isAfter(LocalDateTime.now(horloge))
                || inscrits(id).stream().noneMatch(c -> c.eleveId()==eleve && c.resultat().equals("INSCRIT"))) {
            throw ErreurApi.conflit("VERDICT_IMPOSSIBLE","Vérifiez la date et l’inscription du candidat.","eleve");
        }
        String resultat = v.admis() ? "ADMIS" : "AJOURNE";
        planning.verdict(id,eleve,resultat);
        planning.alerter(eleve,"RESULTAT-"+id,"Résultat de l’examen "+id+" : "+resultat);
        return new Candidat(id,eleve,resultat);
    }
}
