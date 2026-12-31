package ma.ensmr.edudrive.auth;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.stereotype.Component;

@Component
@Profile("p1")
@EnableAsync
@ConditionalOnProperty(name = "edudrive.smtp", havingValue = "true")
class CanalMail implements CanalVerification {
    private final JavaMailSender mail;
    private final String expediteur;

    CanalMail(JavaMailSender mail, @Value("${edudrive.expediteur}") String expediteur) {
        this.mail = mail;
        this.expediteur = expediteur;
    }

    @Async
    public void envoyer(String contact, String motif, String code) {
        if (!contact.contains("@")) {
            new CanalConsole().envoyer(contact, motif, code);
            return;
        }
        envoyerMail(contact, "Activation EduDrive", "Votre code d’activation est " + code);
    }

    @Async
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
        }
    }
}
