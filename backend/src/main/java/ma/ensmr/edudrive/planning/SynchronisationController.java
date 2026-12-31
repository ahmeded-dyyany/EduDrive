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
class SynchronisationController {
    private final Planning planning;
    private final PlanningService service;
    private final tools.jackson.databind.ObjectMapper json;

    SynchronisationController(Planning planning, PlanningService service, tools.jackson.databind.ObjectMapper json) {
        this.planning = planning;
        this.service = service;
        this.json = json;
    }

    enum Action { DEMARRAGE, FIN, EVALUATION }
    record Saisie(@NotBlank @Pattern(regexp="[a-zA-Z0-9_-]{1,80}") String operationId,
                  @NotNull @PositiveOrZero Long revision, @NotNull Action action,
                  LocalDateTime dateLocale, @Valid PlanningController.Note evaluation) {}
    record Accuse(long leconId, long revision, boolean dejaAppliquee) {}

    @PostMapping("/lecons/{id}/synchronisation")
    @Transactional
    Accuse appliquer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Saisie s) {
        long moniteur = Long.parseLong(jwt.getSubject());
        planning.verrouiller();
        service.leconDuMoniteur(moniteur, id);
        String contenu = json.writeValueAsString(s);
        var precedente = planning.operation(moniteur,s.operationId());
        if (precedente.isPresent()) {
            var op = precedente.get();
            if (op.leconId()!=id || !op.contenu().equals(contenu)) {
                throw ErreurApi.conflit("OPERATION_REUTILISEE","Identifiant déjà utilisé pour une autre action.","operationId");
            }
            return new Accuse(id,op.revision(),true);
        }
        if (planning.revision(id)!=s.revision()) {
            throw ErreurApi.conflit("REVISION_OBSOLETE","Rechargez la leçon avant de synchroniser.","revision");
        }
        if (s.action()==Action.EVALUATION) {
            var e = s.evaluation();
            if (e==null) throw ErreurApi.refus("NOTE_MANQUANTE","Ajoutez une évaluation.","evaluation");
            service.evaluer(moniteur,new Evaluation(id,e.competence().strip(),e.niveau(),e.commentaire()));
        } else {
            if (s.dateLocale()==null || s.evaluation()!=null) {
                throw ErreurApi.refus("SAISIE_INVALIDE","Précisez uniquement la date de la transition.","dateLocale");
            }
            Statut cible = s.action()==Action.DEMARRAGE ? Statut.EN_COURS : Statut.TERMINEE;
            service.transitionDatee(moniteur,id,cible,s.dateLocale());
        }
        long revision = planning.revision(id);
        planning.memoriser(moniteur,s.operationId(),new Operation(id,revision,contenu));
        return new Accuse(id,revision,false);
    }
}
