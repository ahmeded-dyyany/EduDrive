package ma.ensmr.edudrive.planning;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Profile("postgres")
@ConditionalOnProperty(name="edudrive.smtp", havingValue="true")
public class Relances {
    private final JdbcClient jdbc;
    private final JavaMailSender mail;
    private final String expediteur;
    private final int heures;

    Relances(JdbcClient jdbc, JavaMailSender mail, @Value("${edudrive.expediteur}") String expediteur,
             @Value("${edudrive.relance-heures:24}") int heures) {
        if (heures < 1 || heures > 720) throw new IllegalArgumentException("Délai de relance invalide");
        this.jdbc = jdbc;
        this.mail = mail;
        this.expediteur = expediteur;
        this.heures = heures;
    }

    record Destinataire(long id, String adresse, boolean forfait, boolean dossier) {}

    List<Destinataire> aRelancer() {
        return jdbc.sql("""
                SELECT u.id,coalesce(u.email,u.contact) AS adresse,
                    bool_or(a.cle='SOLDE' AND coalesce(f.solde,1)<=0) AS forfait,
                    bool_or(a.cle LIKE 'DOSSIER-%' AND (d.id IS NULL OR d.statut IN ('MANQUANT','EXPIRE')
                        OR coalesce(d.expiration <= CURRENT_DATE,false))) AS dossier
                FROM alerte a JOIN utilisateur u ON u.id=a.destinataire
                LEFT JOIN forfait f ON f.eleve_id=u.id
                LEFT JOIN document d ON d.eleve_id=u.id AND d.lecon_id IS NULL
                    AND d.nature=split_part(a.cle,'-',2)
                WHERE u.actif AND u.role='ELEVE' AND coalesce(u.email,u.contact) LIKE '%@%'
                    AND a.relance_le IS NULL AND a.cree_le <= now() - interval '1 hour' * ?
                    AND (a.cle='SOLDE' AND f.solde<=0 OR a.cle LIKE 'DOSSIER-%'
                        AND (d.id IS NULL OR d.statut IN ('MANQUANT','EXPIRE') OR d.expiration <= CURRENT_DATE))
                GROUP BY u.id ORDER BY u.id LIMIT 100
                """).param(heures).query(Destinataire.class).list();
    }

    @Scheduled(fixedDelay=3600000, initialDelay=3600000)
    public void envoyer() {
        for (var d : aRelancer()) {
            if (!d.forfait() && !d.dossier()) continue;
            var message = new SimpleMailMessage();
            message.setFrom(expediteur);
            message.setTo(d.adresse());
            message.setSubject("EduDrive · Mise à jour de votre dossier");
            message.setText("Bonjour,\n" + (d.forfait() ? "Votre forfait est épuisé.\n" : "")
                    + (d.dossier() ? "Votre dossier reste incomplet.\n" : "")
                    + "Merci de contacter le secrétariat de votre auto-école.");
            try {
                mail.send(message);
                jdbc.sql("""
                        UPDATE alerte SET relance_le=now() WHERE destinataire=? AND relance_le IS NULL
                        AND cree_le <= now() - interval '1 hour' * ?
                        AND ((cle='SOLDE' AND ?) OR (cle LIKE 'DOSSIER-%' AND ?))
                        """).params(d.id(),heures,d.forfait(),d.dossier()).update();
            } catch (org.springframework.mail.MailException e) {
                org.slf4j.LoggerFactory.getLogger(Relances.class).warn("Relance différée ({})",e.getClass().getSimpleName());
            }
        }
    }
}
