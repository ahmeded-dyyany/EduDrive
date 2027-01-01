package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;

import static ma.ensmr.edudrive.planning.Planning.*;

@Service
@Profile("p1")
class PreparationService {
    record Bareme(int competences, int heures, int regularite, int examens, int seuil, int objectifMinutes) {}
    record Score(long eleveId, int score, int seuil, boolean eligible, long minutesRealisees, int semaines,
                 List<String> aConsolider, List<String> badges, LocalDate dateConseillee, String niveau) {}

    private final Planning planning;
    private final ExamensService qcm;
    private final Clock horloge;
    private final QcmPostgres stockage;
    private volatile Bareme bareme = new Bareme(40,25,10,25,80,1200);

    PreparationService(Planning planning, ExamensService qcm, Clock horloge, Optional<QcmPostgres> stockage, @Value("${edudrive.zone}") String zone) {
        this.stockage = stockage.orElse(null);
        this.planning = planning;
        this.qcm = qcm;
        this.horloge = horloge.withZone(ZoneId.of(zone));
    }

    Bareme regler(Bareme b) {
        if (b.competences()<0 || b.heures()<0 || b.regularite()<0 || b.examens()<0
                || (long)b.competences()+b.heures()+b.regularite()+b.examens()!=100
                || b.seuil()<1 || b.seuil()>100 || b.objectifMinutes()<1) {
            throw ErreurApi.refus("BAREME_INVALIDE","Poids positifs ou nuls de somme 100, seuil de 1 à 100 et durée positive.",null);
        }
        if (stockage != null) stockage.regler("preparation", b);
        else bareme = b;
        return b;
    }

    Score calculer(long eleve) {
        var b = stockage == null ? bareme : stockage.parametre("preparation", Bareme.class);
        var niveaux = new TreeMap<String,Integer>(String.CASE_INSENSITIVE_ORDER);
        planning.evaluations(eleve).stream().filter(e -> e.niveau()>0)
                .forEach(e -> niveaux.put(e.competence(),e.niveau()));
        var faibles = niveaux.entrySet().stream().filter(e -> e.getValue()<=2).map(Map.Entry::getKey).toList();
        double competences = niveaux.values().stream().mapToInt(Integer::intValue).average().orElse(0)/4;
        var dates = new TreeSet<LocalDate>();
        long minutes = 0;
        for (var l : planning.lecons()) {
            if (l.eleveId()==eleve && l.statut()==Statut.TERMINEE) {
                dates.add(l.debutReel().toLocalDate().with(DayOfWeek.MONDAY));
                minutes += Duration.between(l.debutReel(),l.finReelle()).toMinutes();
            }
        }
        LocalDate lundi = LocalDate.now(horloge).with(DayOfWeek.MONDAY);
        if (!dates.contains(lundi)) lundi = lundi.minusWeeks(1);
        int semaines = 0;
        while (dates.contains(lundi.minusWeeks(semaines))) semaines++;
        var scores = new ArrayList<Integer>();
        qcm.historique(eleve).stream().filter(r -> r.mode()==ExamensService.Mode.EXAMEN)
                .forEach(r -> scores.add(r.score()));
        var badges = new ArrayList<String>();
        if (!dates.isEmpty()) badges.add("PREMIERE_LECON");
        if (minutes>=600) badges.add("DIX_HEURES");
        if (scores.contains(100)) badges.add("QCM_PARFAIT");
        if (niveaux.getOrDefault("créneau",0)>=3) badges.add("CRENEAU_REUSSI");
        planning.bilans(eleve).forEach(r -> scores.add(r.reussi()?100:0));
        double examens = scores.stream().mapToInt(Integer::intValue).average().orElse(0)/100;
        int score = (int)Math.round(b.competences()*competences + b.heures()*Math.min(1, (double)minutes/b.objectifMinutes())
                + b.regularite()*Math.min(1,semaines/4.0) + b.examens()*examens);
        boolean eligible = score >= b.seuil();
        LocalDate date = eligible ? planning.examens().stream().filter(e -> e.debut().isAfter(LocalDateTime.now(horloge)))
                .filter(e -> planning.candidats().stream().filter(c -> c.examenId()==e.id()).count()<e.capacite())
                .map(e -> e.debut().toLocalDate()).findFirst().orElse(null) : null;
        String niveau = eligible ? "PRET" : score >= b.seuil()/2.0 ? "CONSOLIDATION" : "APPRENTISSAGE";
        return new Score(eleve,score,b.seuil(),eligible,minutes,semaines,faibles,badges,date,niveau);
    }
}
