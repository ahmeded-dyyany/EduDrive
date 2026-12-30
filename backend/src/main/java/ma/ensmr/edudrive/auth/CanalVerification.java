package ma.ensmr.edudrive.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

public interface CanalVerification {
    void envoyer(String contact, String motif, String code);
}

@Component
@Profile("p1")
class CanalConsole implements CanalVerification {
    public void envoyer(String contact, String motif, String code) {
        // Simulation locale du SMS ou de l'e-mail. Aucun code dans la réponse HTTP.
        System.out.printf("[P1 DEMO] %s pour %s : %s%n", motif, contact, code);
    }
}
