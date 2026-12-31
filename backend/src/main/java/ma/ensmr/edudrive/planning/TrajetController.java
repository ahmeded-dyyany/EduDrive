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
@RequestMapping("/lecons/{id}")
@Transactional
class TrajetController {
    private final Planning planning;
    private final EntretienService entretien;
    private final Clock horloge;

    TrajetController(Planning planning, EntretienService entretien, Clock horloge, @Value("${edudrive.zone}") String zone) {
        this.entretien = entretien;
        this.planning = planning;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    record Accord(@NotNull Boolean actif) {}
    record Coordonnees(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                       @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    record Trajet(List<Position> points, long distanceMetres) {}
    record Compteur(@NotNull Boolean depart, @NotNull @Min(0) Integer kilometrage,
                    @NotNull @Min(0) @Max(100) Integer carburant) {}
    record Note(@NotBlank @Size(max=2000) String texte) {}

    private long acteur(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }

    private Lecon participant(Jwt jwt, long id) {
        planning.verrouiller();
        Lecon l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        if (acteur(jwt) != l.eleveId() && acteur(jwt) != l.creneau().moniteurId()) throw ErreurApi.interdit();
        return l;
    }

    private void enCours(Lecon l) {
        if (l.statut() != Statut.EN_COURS) {
            throw ErreurApi.conflit("HORS_SEANCE", "La leçon doit être en cours.", "id");
        }
    }

    @PostMapping("/consentement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void consentir(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Accord accord) {
        var l = participant(jwt,id);
        if (accord.actif()) enCours(l);
        planning.consentir(id,accord.actif());
        planning.tracer(acteur(jwt),"CONSENTEMENT_GPS",id,accord.actif().toString());
    }

    @PostMapping("/positions")
    @ResponseStatus(HttpStatus.CREATED)
    Position position(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Coordonnees point) {
        enCours(participant(jwt,id));
        if (!planning.consentement(id)) throw ErreurApi.interdit();
        var p = new Position(LocalDateTime.now(horloge).truncatedTo(java.time.temporal.ChronoUnit.MICROS),
                point.latitude(),point.longitude());
        planning.enregistrer(id,p);
        return p;
    }

    @GetMapping("/trajet")
    Trajet trajet(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        participant(jwt,id);
        if (!planning.consentement(id)) throw ErreurApi.interdit();
        planning.tracer(acteur(jwt),"LECTURE_GPS",id,"Trajet");
        var points = planning.positions(id);
        double distance = 0;
        for (int i = 1; i < points.size(); i++) distance += metres(points.get(i-1),points.get(i));
        return new Trajet(points,Math.round(distance));
    }

    private double metres(Position a, Position b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double h = Math.pow(Math.sin((lat2-lat1)/2),2) + Math.cos(lat1)*Math.cos(lat2)
                * Math.pow(Math.sin(Math.toRadians(b.longitude()-a.longitude())/2),2);
        return 12_742_000 * Math.asin(Math.sqrt(Math.min(1,h)));
    }

    @PostMapping("/releves")
    Map<String,Integer> relever(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Compteur demande) {
        var l = participant(jwt,id);
        enCours(l);
        var precedents = planning.releves(id);
        long vehicule = l.creneau().vehiculeId();
        if (precedents.size() != (demande.depart() ? 0 : 1) || demande.kilometrage() < planning.kilometrage(vehicule)) {
            throw ErreurApi.conflit("RELEVE_INCOHERENT", "Vérifiez l’ordre et le kilométrage.", "kilometrage");
        }
        planning.relever(id,vehicule,new Releve(demande.depart(),demande.kilometrage(),demande.carburant()));
        entretien.verifier(vehicule);
        return Map.of("distanceKm",demande.depart() ? 0 : demande.kilometrage()-precedents.getFirst().kilometrage());
    }

    @PostMapping("/note-privee")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void annoter(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody Note note) {
        Lecon l = participant(jwt,id);
        if (l.statut() != Statut.TERMINEE) throw ErreurApi.conflit("LECON_NON_TERMINEE","Terminez la leçon.","id");
        planning.annoter(id,acteur(jwt),note.texte());
        planning.tracer(acteur(jwt),"NOTE_PRIVEE",id,"Modification");
    }

    @GetMapping("/note-privee")
    Note lire(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        Lecon l = planning.lecon(id).orElseThrow(() -> ErreurApi.introuvable("id"));
        long moniteur = l.creneau().moniteurId();
        if (acteur(jwt) != moniteur && !"ADMINISTRATEUR".equals(jwt.getClaimAsString("role"))) throw ErreurApi.interdit();
        planning.tracer(acteur(jwt),"LECTURE_NOTE",id,"Note privée");
        return new Note(planning.annotation(id,moniteur).orElseThrow(() -> ErreurApi.introuvable("id")));
    }
}
