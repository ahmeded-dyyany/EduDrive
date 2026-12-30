package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Service
@Profile("p1")
class InscriptionService {
    private static final int VALIDITE = 600;
    private static final int ESSAIS = 5;
    private final SecureRandom aleatoire = new SecureRandom();
    private final Map<String, Code> codes = new HashMap<>();
    private final Comptes comptes;
    private final PasswordEncoder encoder;
    private final Jetons jetons;
    private final Clock horloge;
    private final CanalVerification canal;

    private enum Motif { ACTIVATION, REINITIALISATION }
    private record Code(long compteId, Motif motif, String valeur, Instant expiration, int essais) {}
    record Envoi(int expiresIn) {}

    InscriptionService(Comptes comptes, PasswordEncoder encoder, Jetons jetons, Clock horloge,
                       CanalVerification canal) {
        this.comptes = comptes;
        this.encoder = encoder;
        this.jetons = jetons;
        this.horloge = horloge;
        this.canal = canal;
    }

    static String contact(String saisie) {
        String valeur = saisie.strip().toLowerCase(Locale.ROOT);
        if (valeur.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) return valeur;
        String numero = valeur.replaceAll("[ .()-]", "");
        if (numero.matches("0[5-7][0-9]{8}")) return "+212" + numero.substring(1);
        if (numero.matches("\\+[1-9][0-9]{7,14}")) return numero;
        throw ErreurApi.refus("CONTACT_INVALIDE", "Indiquez un e-mail ou un téléphone valide.", "contact");
    }

    private String hacher(String motDePasse) {
        if (motDePasse.length() < 8 || motDePasse.getBytes(StandardCharsets.UTF_8).length > 72
                || motDePasse.codePoints().noneMatch(Character::isUpperCase)
                || motDePasse.codePoints().noneMatch(Character::isDigit)
                || motDePasse.codePoints().noneMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c))) {
            throw ErreurApi.refus("MOT_DE_PASSE_FAIBLE",
                    "Utilisez au moins 8 caractères, une majuscule, un chiffre et un caractère spécial.", "motDePasse");
        }
        return encoder.encode(motDePasse);
    }

    synchronized Envoi inscrire(String saisie, String nom, String motDePasse) {
        String contact = contact(saisie);
        var compte = comptes.inscrireEleve(contact, nom.strip(), hacher(motDePasse));
        envoyer(contact, compte.id(), Motif.ACTIVATION);
        return new Envoi(VALIDITE);
    }

    synchronized Envoi renvoyer(String saisie) {
        String contact = contact(saisie);
        Code precedent = codes.get(contact);
        if (precedent != null && precedent.motif() == Motif.ACTIVATION) {
            envoyer(contact, precedent.compteId(), Motif.ACTIVATION);
        }
        return new Envoi(VALIDITE);
    }

    synchronized Envoi oublier(String saisie) {
        String contact = contact(saisie);
        if (!contact.contains("@")) {
            throw ErreurApi.refus("EMAIL_REQUIS", "Indiquez votre adresse e-mail.", "contact");
        }
        comptes.parContact(contact).filter(Compte::actif)
                .ifPresent(c -> envoyer(contact, c.id(), Motif.REINITIALISATION));
        return new Envoi(VALIDITE);
    }

    private void envoyer(String contact, long id, Motif motif) {
        String valeur = String.format(Locale.ROOT, "%06d", aleatoire.nextInt(1_000_000));
        codes.put(contact, new Code(id, motif, valeur, horloge.instant().plusSeconds(VALIDITE), 0));
        canal.envoyer(contact, motif.name(), valeur);
    }

    synchronized void activer(String saisie, String valeur) {
        comptes.activer(consommer(contact(saisie), valeur, Motif.ACTIVATION));
    }

    synchronized void reinitialiser(String saisie, String valeur, String motDePasse) {
        String hachage = hacher(motDePasse);
        long id = consommer(contact(saisie), valeur, Motif.REINITIALISATION);
        comptes.changerMotDePasse(id, hachage);
        jetons.revoquer(id);
    }

    private long consommer(String contact, String valeur, Motif motif) {
        Code code = codes.get(contact);
        if (code == null || code.motif() != motif || code.essais() >= ESSAIS
                || !code.expiration().isAfter(horloge.instant())) {
            throw ErreurApi.authentification();
        }
        if (!MessageDigest.isEqual(code.valeur().getBytes(StandardCharsets.US_ASCII),
                valeur.getBytes(StandardCharsets.US_ASCII))) {
            codes.put(contact, new Code(code.compteId(), motif, code.valeur(), code.expiration(), code.essais() + 1));
            throw ErreurApi.authentification();
        }
        codes.remove(contact);
        return code.compteId();
    }
}
