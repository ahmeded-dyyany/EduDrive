package ma.ensmr.edudrive.planning;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@Profile("p1")
@EnableScheduling
public class Rappels {
    private final Planning planning;
    private final EntretienService entretien;
    private final PreparationService preparation;
    private final ma.ensmr.edudrive.auth.Comptes comptes;
    private final Clock horloge;
    private final int joursPieces;

    Rappels(Planning planning, Clock horloge, PreparationService preparation, EntretienService entretien,
            ma.ensmr.edudrive.auth.Comptes comptes,
            @Value("${edudrive.zone}") String zone,
            @Value("${edudrive.alerte-pieces-jours:7}") int joursPieces) {
        this.joursPieces = joursPieces;
        this.preparation = preparation;
        this.entretien = entretien;
        this.comptes = comptes;
        this.planning = planning;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    @Scheduled(fixedDelay = 60000, initialDelayString = "${edudrive.demarrage-rappels:60000}")
    @Transactional
    public void notifier() {
        planning.verrouiller();
        planning.parc().stream().filter(v -> v.etat().equals("DISPONIBLE")).forEach(v -> entretien.verifier(v.id()));
        var maintenant = LocalDateTime.now(horloge);
        planning.rappelerPieces(maintenant.toLocalDate(), joursPieces);
        for (var f : planning.forfaits()) {
            long id = f.eleveId();
            if (f.soldeMinutes() <= 60) planning.alerter(id,"SOLDE","Solde restant : "+f.getSoldeAffiche());
            else planning.retirerAlerte(id,"SOLDE");
            if (!f.finValidite().isAfter(maintenant.toLocalDate().plusDays(7))) {
                planning.alerter(id,"FIN-"+f.finValidite(),"Échéance du forfait : "+f.finValidite());
            }
            var score = preparation.calculer(id);
            for (long secretaire : comptes.actifs(ma.ensmr.edudrive.auth.Compte.Role.SECRETAIRE)) {
                if (score.eligible()) planning.alerter(secretaire,"PRET-"+id,"Élève "+id+" prêt pour l’examen.");
                else planning.retirerAlerte(secretaire,"PRET-"+id);
            }
        }
        for (var e : planning.examens()) {
            if (!e.debut().isAfter(maintenant) || e.debut().isAfter(maintenant.plusDays(1))) continue;
            planning.candidats().stream().filter(c -> c.examenId()==e.id() && c.resultat().equals("INSCRIT"))
                    .forEach(c -> planning.alerter(c.eleveId(),"EXAMEN-"+e.id(),"Rappel d’examen : "+e.debut()+" à "+e.lieu()));
        }
        for (var l : planning.lecons()) {
            var debut = l.creneau().debut();
            if (l.statut() != Planning.Statut.CONFIRMEE || !debut.isAfter(maintenant)
                    || debut.isAfter(maintenant.plusHours(8))) continue;
            int heures = debut.isAfter(maintenant.plusHours(1)) ? 8 : 1;
            if (planning.rappeler(l.id(),debut,heures)) {
                planning.notifier(l.eleveId(),l.id(),"Rappel de conduite le " + debut + " à " + l.creneau().lieu());
            }
        }
    }
}
