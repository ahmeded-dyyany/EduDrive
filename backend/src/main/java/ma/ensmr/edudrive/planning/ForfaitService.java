package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import ma.ensmr.edudrive.auth.Compte;
import ma.ensmr.edudrive.auth.Comptes;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static ma.ensmr.edudrive.planning.Planning.*;

@Service
@Profile("p1")
public class ForfaitService {
    private final Planning planning;
    private final Comptes comptes;
    private final ReservationService reservations;
    private final Clock horloge;

    ForfaitService(Planning planning, Comptes comptes, ReservationService reservations,
                   Clock horloge, @Value("${edudrive.zone}") String zone) {
        this.planning = planning;
        this.comptes = comptes;
        this.reservations = reservations;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    List<Modele> modeles() { return planning.modeles(); }

    @Transactional
    List<Mouvement> historique(long secretaire, long eleve) {
        planning.forfait(eleve).orElseThrow(() -> ErreurApi.introuvable("eleveId"));
        var mouvements = planning.mouvements(eleve);
        planning.tracer(secretaire, "LECTURE_FORFAIT", eleve, "Historique des mouvements");
        return mouvements;
    }

    @Transactional
    public Forfait attribuer(long secretaire, long eleve, long modeleId) {
        planning.verrouiller();
        comptes.parId(eleve).filter(c -> c.actif() && c.role() == Compte.Role.ELEVE)
                .orElseThrow(() -> ErreurApi.introuvable("eleveId"));
        if (planning.forfait(eleve).isPresent()) {
            throw ErreurApi.conflit("FORFAIT_EXISTANT", "Un forfait est déjà attribué.", "eleveId");
        }
        Modele modele = planning.modeles().stream().filter(m -> m.id() == modeleId).findFirst()
                .orElseThrow(() -> ErreurApi.introuvable("modeleId"));
        var forfait = new Forfait(eleve, modele.minutes(), LocalDate.now(horloge).plusDays(modele.jours()),
                modele.minutes(), modele.examensBlancs());
        planning.attribuer(forfait, modeleId);
        planning.ajuster(eleve, 0, "ATTRIBUTION", secretaire, modele.nom());
        return forfait;
    }

    @Transactional
    Forfait prolonger(long secretaire, long eleve, LocalDate fin, String motif) {
        planning.verrouiller();
        Forfait ancien = reservations.forfait(eleve);
        if (!fin.isAfter(ancien.finValidite()) || fin.isBefore(LocalDate.now(horloge))) {
            throw ErreurApi.refus("DATE_INVALIDE", "La nouvelle échéance doit prolonger le forfait.", "finValidite");
        }
        planning.prolonger(eleve, fin);
        planning.ajuster(eleve, 0, "PROLONGATION", secretaire, ancien.finValidite() + " → " + fin + " — " + motif);
        return reservations.forfait(eleve);
    }

    @Transactional
    Forfait ajuster(long secretaire, long eleve, int minutes, String motif) {
        planning.verrouiller();
        int solde = reservations.forfait(eleve).soldeMinutes();
        if (minutes == 0 || (minutes < 0 && solde + minutes < 0)) {
            throw ErreurApi.refus("AJUSTEMENT_INVALIDE", "Vérifiez la variation et le solde.", "minutes");
        }
        planning.ajuster(eleve, minutes, "AJUSTEMENT", secretaire, motif);
        return reservations.forfait(eleve);
    }

    @Transactional
    Derogation autoriser(long secretaire, long eleve, long creneauId, String operationId, String motif) {
        planning.verrouiller();
        if (planning.parOperation(eleve, operationId).isPresent() || planning.derogation(eleve, operationId).isPresent()) {
            throw ErreurApi.conflit("OPERATION_REUTILISEE", "Cet identifiant est déjà utilisé.", "operationId");
        }
        Creneau c = planning.creneau(creneauId).orElseThrow(() -> ErreurApi.introuvable("creneauId"));
        int manque = -reservations.calculerSolde(eleve, c, null);
        if (manque <= 0) {
            throw ErreurApi.refus("DEROGATION_INUTILE", "Le solde est suffisant.", "creneauId");
        }
        var decision = new Derogation(eleve, operationId, creneauId, manque, secretaire, motif);
        planning.autoriser(decision);
        planning.tracer(secretaire, "DEROGATION", eleve, manque + " " + motif);
        return decision;
    }
}
