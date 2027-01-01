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
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private CompteursPostgres stockage;
    private final Map<Cle, Fenetre> compteurs = new HashMap<>();
    private Instant prochainNettoyage = Instant.MIN;

    LimitesAuth(Clock horloge) {
        this.horloge = horloge;
    }

    synchronized void compter(Action action, String contact) {
        int maximum = action == Action.ENVOI ? 3 : 5;
        if (stockage != null) {
            if (!stockage.compter(action.name(),contact,maximum)) throw limite();
            return;
        }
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
        if (f.nombre() >= maximum) throw limite();
        compteurs.put(cle, new Fenetre(f.fin(), f.nombre() + 1));
    }

    synchronized void succes(Action action, String contact) {
        if (stockage != null) stockage.effacer(action.name(),contact);
        else compteurs.remove(new Cle(action, contact));
    }

    private ErreurApi limite() {
        return new ErreurApi(HttpStatus.TOO_MANY_REQUESTS, "TROP_DE_TENTATIVES",
                "Trop de demandes. Réessayez dans cinq minutes.", null);
    }
}
