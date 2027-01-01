package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.auth.Comptes;
import ma.ensmr.edudrive.auth.Compte.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

@Service
@Profile("p1")
class EntretienService {
    private final Planning planning;
    private final GestionJdbc gestion;
    private final Comptes comptes;
    private final Clock horloge;

    EntretienService(Planning planning, GestionJdbc gestion, Comptes comptes,
                     Clock horloge,@Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.gestion = gestion;
        this.comptes = comptes;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    boolean depasse(long id) {
        int km = planning.kilometrage(id);
        var date = LocalDate.now(horloge);
        return gestion.echeances(id).stream().anyMatch(e ->
                e.kmLimite()!=null && km>=e.kmLimite() || e.dateLimite()!=null && !date.isBefore(e.dateLimite()));
    }

    void verifier(long id) {
        if (!depasse(id)) {
            int km = planning.kilometrage(id);
            var limite = LocalDate.now(horloge).plusDays(7);
            for (var e : gestion.echeances(id)) {
                if ((e.kmLimite()!=null && e.kmLimite()-km<=500)
                        || (e.dateLimite()!=null && !e.dateLimite().isAfter(limite))) {
                    for (long admin : comptes.actifs(Role.ADMINISTRATEUR)) {
                        planning.alerter(admin,"PREAVIS-"+id+"-"+e.kmLimite()+"-"+e.dateLimite(),
                                "Entretien à prévoir pour le véhicule "+id+" sous 7 jours ou 500 km.");
                    }
                }
            }
            return;
        }
        var voiture = planning.parc().stream().filter(v -> v.id()==id && v.etat().equals("DISPONIBLE")).findFirst();
        if (voiture.isEmpty()) return;
        planning.etatVehicule(id,"MAINTENANCE");
        planning.tracer(0,"MAINTENANCE",id,"Échéance atteinte");
        var message = "Entretien requis pour le véhicule "+id+". Vérifiez les affectations.";
        for (var role : java.util.List.of(Role.SECRETAIRE,Role.ADMINISTRATEUR)) {
            for (long auteur : comptes.actifs(role)) planning.alerter(auteur,"MAINTENANCE-"+id,message);
        }
        planning.lecons().stream().filter(l -> l.statut()==Planning.Statut.CONFIRMEE && l.creneau().vehiculeId()==id)
                .forEach(l -> planning.notifier(l.creneau().moniteurId(),l.id(),message));
    }

    void remiseEnService(long id) {
        for (var role : java.util.List.of(Role.SECRETAIRE,Role.ADMINISTRATEUR)) {
            for (long auteur : comptes.actifs(role)) planning.retirerAlerte(auteur,"MAINTENANCE-"+id);
        }
    }
}
