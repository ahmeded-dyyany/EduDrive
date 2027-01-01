package ma.ensmr.edudrive.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

public interface CanalVerification {
    void envoyer(String contact, String motif, String code);
    void recuperer(String contact, String code, String lien);
}

@Component
@ConditionalOnProperty(name = "edudrive.smtp", havingValue = "false", matchIfMissing = true)
@Profile("p1 & !livraison")
class CanalConsole implements CanalVerification {
    public void recuperer(String contact, String code, String lien) {
        envoyer(contact, "REINITIALISATION", code);
        System.out.println("[P1 DEMO] " + lien);
    }

    public void envoyer(String contact, String motif, String code) {
        // Simulation locale du SMS ou de l'e-mail. Aucun code dans la réponse HTTP.
        System.out.printf("[P1 DEMO] %s pour %s : %s%n", motif, contact, code);
    }
}
