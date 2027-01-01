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
class GestionController {
    private final Planning planning;
    private final GestionJdbc gestion;
    private final EntretienService entretien;
    private final ma.ensmr.edudrive.auth.Comptes comptes;

    GestionController(Planning planning, GestionJdbc gestion, EntretienService entretien, ma.ensmr.edudrive.auth.Comptes comptes) {
        this.planning=planning;
        this.gestion=gestion;
        this.entretien=entretien;
        this.comptes=comptes;
    }

    enum Gravite { FAIBLE, MOYENNE, GRAVE }
    enum Nature { VIDANGE, PNEUS, FREINS, CONTROLE_TECHNIQUE, ASSURANCE }
    record Declaration(@NotBlank @Size(max=64) String nature, @NotNull Gravite gravite,
                       @NotBlank @Size(max=1000) String description) {}
    record Texte(@NotBlank @Size(max=1000) String texte) {}
    record Entretien(@NotNull Nature nature, LocalDate dateLimite, @Positive Integer kmLimite) {}
    record Annonce(@NotEmpty @Size(max=200) Set<@NotNull @Positive Long> destinataires,
                   @NotBlank @Size(max=280) String message) {}

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    private Compte.Role role(Jwt jwt) { return Compte.Role.valueOf(jwt.getClaimAsString("role")); }

    private Lecon verifier(Jwt jwt,long id) {
        var l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (role(jwt)!=Compte.Role.SECRETAIRE && l.eleveId()!=acteur(jwt)
                && l.creneau().moniteurId()!=acteur(jwt)) throw ErreurApi.interdit();
        return l;
    }

    @GetMapping("/lecons/{id}/messages")
    List<GestionJdbc.Message> fil(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        verifier(jwt,id);
        planning.tracer(acteur(jwt),"LECTURE_FIL",id,"Discussion de leçon");
        return gestion.fil(id);
    }

    @PostMapping("/lecons/{id}/messages")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ecrire(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Texte t) {
        planning.verrouiller();
        var l = verifier(jwt,id);
        gestion.ecrire(id,acteur(jwt),t.texte().strip());
        var destinataires = new HashSet<>(comptes.actifs(Compte.Role.SECRETAIRE));
        destinataires.add(l.eleveId());
        destinataires.add(l.creneau().moniteurId());
        destinataires.remove(acteur(jwt));
        destinataires.forEach(a -> planning.notifier(a,id,"Nouveau message sur votre leçon."));
    }

    @PostMapping("/annonces")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void annoncer(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Annonce a) {
        planning.verrouiller();
        var destinataires = new HashSet<>(comptes.actifs(Compte.Role.ELEVE));
        destinataires.addAll(comptes.actifs(Compte.Role.MONITEUR));
        if (!destinataires.containsAll(a.destinataires())) throw ErreurApi.refus("DESTINATAIRE_INVALIDE","Vérifiez les destinataires.","destinataires");
        String cle = "ANNONCE-"+UUID.randomUUID();
        a.destinataires().forEach(id -> planning.alerter(id,cle,a.message()));
        planning.tracer(acteur(jwt),"ANNONCE",acteur(jwt),a.destinataires().size()+" destinataires");
    }

    @PostMapping("/lecons/{id}/signalements")
    @ResponseStatus(HttpStatus.CREATED)
    GestionJdbc.Signalement signaler(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Declaration d) {
        planning.verrouiller();
        var l = verifier(jwt,id);
        Long vehicule = role(jwt)==Compte.Role.MONITEUR ? l.creneau().vehiculeId() : null;
        long numero = gestion.declarer(acteur(jwt),id,vehicule,d.nature(),d.gravite().name(),d.description());
        informer(numero,id,vehicule!=null,"DECLARE");
        return gestion.signalement(numero).orElseThrow();
    }

    private void informer(long numero,long lecon,boolean incident,String etat) {
        var equipe = new ArrayList<>(comptes.actifs(Compte.Role.SECRETAIRE));
        if (incident) equipe.addAll(comptes.actifs(Compte.Role.ADMINISTRATEUR));
        equipe.forEach(a -> planning.notifier(a,lecon,"Signalement "+numero+" : "+etat));
    }

    @GetMapping("/signalements")
    List<GestionJdbc.Signalement> signalements(@AuthenticationPrincipal Jwt jwt) {
        return gestion.signalements().stream().filter(d -> d.auteur()==acteur(jwt) || role(jwt)==Compte.Role.SECRETAIRE
                || role(jwt)==Compte.Role.ADMINISTRATEUR && d.vehiculeId()!=null).toList();
    }

    @PostMapping("/signalements/{id}/avancer")
    GestionJdbc.Signalement avancer(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestParam String statutInitial) {
        planning.verrouiller();
        var d = gestion.signalement(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (role(jwt)==Compte.Role.ADMINISTRATEUR && d.vehiculeId()==null) throw ErreurApi.interdit();
        if (!d.statut().equals(statutInitial) || d.statut().equals("RESOLU")) {
            throw ErreurApi.conflit("ETAT_INCOMPATIBLE","Actualisez le signalement.","statutInitial");
        }
        String suivant = d.statut().equals("DECLARE") ? "PRIS_EN_CHARGE" : "RESOLU";
        gestion.avancer(id,suivant);
        planning.tracer(acteur(jwt),"SIGNALEMENT",id,d.statut()+" vers "+suivant);
        informer(id,d.leconId(),d.vehiculeId()!=null,suivant);
        planning.notifier(d.auteur(),d.leconId(),"Signalement "+id+" : "+suivant);
        return gestion.signalement(id).orElseThrow();
    }

    @GetMapping("/vehicules/{id}/echeances")
    List<GestionJdbc.Echeance> echeances(@PathVariable long id) { return gestion.echeances(id); }

    @PostMapping("/vehicules/{id}/echeances")
    GestionJdbc.Echeance programmer(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@Valid @RequestBody Entretien d) {
        planning.verrouiller();
        if (planning.parc().stream().noneMatch(v -> v.id()==id)) throw ErreurApi.introuvable("id");
        if (d.dateLimite()==null && d.kmLimite()==null) throw ErreurApi.refus("ECHEANCE_ABSENTE","Indiquez une date ou un kilométrage.",null);
        var e = new GestionJdbc.Echeance(id,d.nature().name(),d.dateLimite(),d.kmLimite());
        gestion.enregistrer(e);
        planning.tracer(acteur(jwt),"ENTRETIEN",id,e.toString());
        entretien.verifier(id);
        return e;
    }
}
