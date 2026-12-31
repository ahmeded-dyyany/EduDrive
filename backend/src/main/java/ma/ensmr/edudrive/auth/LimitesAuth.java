package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
@Profile("p1")
class LimitesAuth {
    enum Action { CONNEXION, ENVOI, SECOND_FACTEUR }
    private record Cle(Action action, String contact) {}
    private record Fenetre(Instant fin, int nombre) {}

    private final Clock horloge;
    private final Map<Cle, Fenetre> compteurs = new HashMap<>();
    private Instant prochainNettoyage = Instant.MIN;

    LimitesAuth(Clock horloge) {
        this.horloge = horloge;
    }

    synchronized void compter(Action action, String contact) {
        Instant maintenant = horloge.instant();
        if (!maintenant.isBefore(prochainNettoyage)) {
            compteurs.values().removeIf(f -> !maintenant.isBefore(f.fin()));
            prochainNettoyage = maintenant.plusSeconds(60);
        }
        Cle cle = new Cle(action, contact);
        Fenetre f = compteurs.get(cle);
        if (f == null || !maintenant.isBefore(f.fin())) {
            if (compteurs.size() >= 10000 && f == null) throw limite();
            f = new Fenetre(maintenant.plusSeconds(300), 0);
        }
        if (f.nombre() >= (action == Action.ENVOI ? 3 : 5)) throw limite();
        compteurs.put(cle, new Fenetre(f.fin(), f.nombre() + 1));
    }

    synchronized void succes(Action action, String contact) {
        compteurs.remove(new Cle(action, contact));
    }

    private ErreurApi limite() {
        return new ErreurApi(HttpStatus.TOO_MANY_REQUESTS, "TROP_DE_TENTATIVES",
                "Trop de demandes. Réessayez dans cinq minutes.", null);
    }
}
