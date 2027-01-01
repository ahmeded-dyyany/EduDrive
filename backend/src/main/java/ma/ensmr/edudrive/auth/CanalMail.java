package ma.ensmr.edudrive.auth;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@Profile("p1")
@ConditionalOnProperty(name = "edudrive.smtp", havingValue = "true")
class CanalMail implements CanalVerification {
    private final JavaMailSender mail;
    private final String expediteur;
    private final java.util.Optional<CanalSms> sms;

    CanalMail(JavaMailSender mail, @Value("${edudrive.expediteur}") String expediteur) {
        this(mail, expediteur, java.util.Optional.empty());
    }

    @org.springframework.beans.factory.annotation.Autowired
    CanalMail(JavaMailSender mail, @Value("${edudrive.expediteur}") String expediteur, java.util.Optional<CanalSms> sms) {
        this.sms = sms;
        this.mail = mail;
        this.expediteur = expediteur;
    }

    public void envoyer(String contact, String motif, String code) {
        if (!contact.contains("@")) {
            sms.orElseThrow(() -> new ma.ensmr.edudrive.api.ErreurApi(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "SMS_NON_CONFIGURE", "Utilisez une adresse e-mail pour l’activation.", "contact")).envoyer(contact, code);
            return;
        }
        envoyerMail(contact, "Activation EduDrive", "Votre code d’activation est " + code);
    }

    public void recuperer(String contact, String code, String lien) {
        envoyerMail(contact, "Mot de passe EduDrive",
                "Choisissez un nouveau mot de passe sur cette page :\n" + lien
                + "\nOu saisissez ce code dans EduDrive : " + code);
    }

    private void envoyerMail(String contact, String sujet, String texte) {
        var message = new SimpleMailMessage();
        message.setFrom(expediteur);
        message.setTo(contact);
        message.setSubject(sujet);
        message.setText(texte + "\nValidité de 10 minutes. Si vous n’êtes pas à l’origine de cette demande, ignorez ce message.");
        try {
            mail.send(message);
        } catch (MailException e) {
            LoggerFactory.getLogger(CanalMail.class).error("Échec de livraison du courriel EduDrive ({})", e.getClass().getSimpleName());
            throw new ma.ensmr.edudrive.api.ErreurApi(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "COURRIEL_INDISPONIBLE", "Le service de messagerie est momentanément indisponible.", null);
        }
    }
}
