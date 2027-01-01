package ma.ensmr.edudrive.planning;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@Profile("postgres")
@SecurityRequirement(name="bearerAuth")
class FluxPlanning {
    static final Set<String> CHANGEMENTS = Set.of("RESERVATION", "ANNULATION", "PUBLICATION", "REAFFECTATION",
            "DECISION_PLAGE", "VEHICULE", "MAINTENANCE", "REPORT", "DEMARRAGE", "FIN", "TERMINEE", "EN_COURS",
            "ABSENT", "SUSPENSION", "REACTIVATION", "MODIFICATION_PROFIL", "DELAI_RESERVATION",
            "MODIFICATION_VEHICULE", "MODIFICATION_PERSONNEL");
    record Changement(Long destinataire) {}
    private record Abonne(long id, UUID session, Instant expiration, SseEmitter flux) {}
    private final Set<Abonne> abonnes = ConcurrentHashMap.newKeySet();
    private final JdbcClient jdbc;

    FluxPlanning(JdbcClient jdbc) { this.jdbc = jdbc; }

    @GetMapping(value="/moi/flux", produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter ouvrir(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(jwt.getSubject());
        if (abonnes.stream().filter(a -> a.id() == id).count() >= 4) {
            throw ErreurApi.conflit("FLUX_MULTIPLES", "Fermez une connexion avant de recommencer.", null);
        }
        var flux = new SseEmitter(60000L);
        var abonne = new Abonne(id, UUID.fromString(jwt.getClaimAsString("sid")), jwt.getExpiresAt(), flux);
        abonnes.add(abonne);
        flux.onCompletion(() -> abonnes.remove(abonne));
        flux.onTimeout(() -> abonnes.remove(abonne));
        flux.onError(e -> abonnes.remove(abonne));
        envoyer(abonne,"actualiser");
        return flux;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    void diffuser(Changement changement) {
        for (var a : abonnes) {
            if (changement.destinataire() != null && changement.destinataire() != a.id()) continue;
            if (!a.expiration().isAfter(Instant.now()) || !active(a)) {
                abonnes.remove(a);
                a.flux().complete();
            } else {
                envoyer(a, changement.destinataire() == null ? "planning" : "notifications");
            }
        }
    }

    private boolean active(Abonne a) {
        try {
            return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM session_compte WHERE id=? AND utilisateur_id=?
                AND revoquee_le IS NULL AND expiration>now())
                """).params(a.session(),a.id()).query(Boolean.class).single();
        } catch (org.springframework.dao.DataAccessException e) {
            return false;
        }
    }

    private void envoyer(Abonne a, String evenement) {
        try {
            a.flux().send(SseEmitter.event().name(evenement).data("actualiser"));
        } catch (IOException | IllegalStateException e) {
            abonnes.remove(a);
            a.flux().complete();
        }
    }
}
