package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

@Service
@Profile("p1")
class ExamensService {
    enum Mode { EXAMEN, THEMES_FAIBLES, ERREURS }
    record Question(long id, String theme, int difficulte, String enonce, List<String> choix, String image) {}
    record Corrige(Question question, int solution, String explication) {}
    record Parametres(int seuil, int secondesParQuestion) {}
    record Sujet(UUID id, Mode mode, Instant echeance, int seuil, List<Question> questions) {}
    record Correction(Corrige corrige, Integer reponse, boolean juste) {}
    record Resultat(UUID id, Mode mode, Instant date, int score, boolean reussi, List<Correction> corrections) {}
    record BilanTheme(String theme, long erreurs, long total, double tauxErreur) {}
    private record Tentative(long eleve, Sujet sujet, List<Corrige> corriges) {}

    private final Clock horloge;
    private final List<Corrige> banque = new ArrayList<>();
    private final Map<UUID,Tentative> enCours = new HashMap<>();
    private final Map<Long,List<Resultat>> historique = new HashMap<>();
    private Parametres parametres = new Parametres(80,60);

    ExamensService(Clock horloge) {
        this.horloge = horloge;
    }

    synchronized Corrige ajouter(ExamensController.Nouvelle d) {
        var choix = d.choix().stream().map(String::strip).toList();
        if (d.solution() >= choix.size() || choix.stream().map(s -> s.toLowerCase(Locale.ROOT)).distinct().count() != choix.size()) {
            throw ErreurApi.refus("CORRIGE_INVALIDE","Vérifiez les choix distincts et l’index de solution.","solution");
        }
        var q = new Question(banque.size()+1L,d.theme().strip().toLowerCase(Locale.ROOT),d.difficulte(),
                d.enonce().strip(),choix,d.image());
        var corrige = new Corrige(q,d.solution(),d.explication().strip());
        banque.add(corrige);
        return corrige;
    }

    synchronized Parametres configurer(int seuil, int secondes) {
        return parametres = new Parametres(seuil,secondes);
    }

    synchronized Sujet commencer(long eleve, ExamensController.Demande demande) {
        Instant maintenant = horloge.instant();
        enCours.values().removeIf(t -> !t.sujet().echeance().isAfter(maintenant));
        if (enCours.values().stream().anyMatch(t -> t.eleve() == eleve)) {
            throw ErreurApi.conflit("QCM_EN_COURS","Terminez le QCM en cours.",null);
        }
        Set<Long> erreurs = new HashSet<>();
        for (var resultat : historique(eleve)) {
            for (var c : resultat.corrections()) {
                if (c.juste()) erreurs.remove(c.corrige().question().id());
                else erreurs.add(c.corrige().question().id());
            }
        }
        var taux = new HashMap<String,Double>();
        themes(eleve).forEach(b -> taux.put(b.theme(), b.tauxErreur()));
        var candidats = new ArrayList<Corrige>();
        for (var corrige : banque) {
            var q = corrige.question();
            if (demande.theme()!=null && !demande.theme().strip().equalsIgnoreCase(q.theme())) continue;
            if (demande.difficulte()!=null && demande.difficulte()!=q.difficulte()) continue;
            if (demande.mode()==Mode.ERREURS && !erreurs.contains(q.id())) continue;
            if (demande.mode()==Mode.THEMES_FAIBLES && taux.getOrDefault(q.theme(),0d)==0) continue;
            candidats.add(corrige);
        }
        if (candidats.isEmpty()) throw ErreurApi.refus("QCM_VIDE","Aucune question pour cette sélection.","mode");
        Collections.shuffle(candidats);
        if (demande.mode()==Mode.THEMES_FAIBLES) {
            candidats.sort(Comparator.comparingDouble(c -> -taux.get(c.question().theme())));
        }
        var selection = candidats.stream().limit(demande.nombre()).toList();
        var sujet = new Sujet(UUID.randomUUID(),demande.mode(),maintenant.plusSeconds((long)selection.size()
                * parametres.secondesParQuestion()),parametres.seuil(),selection.stream().map(Corrige::question).toList());
        enCours.put(sujet.id(),new Tentative(eleve,sujet,selection));
        return sujet;
    }

    synchronized Sujet courant(long eleve) {
        return enCours.values().stream().filter(t -> t.eleve()==eleve && t.sujet().echeance().isAfter(horloge.instant()))
                .findFirst().orElseThrow(() -> ErreurApi.introuvable("id")).sujet();
    }

    synchronized Resultat corriger(long eleve, UUID id, Map<Long,Integer> reponses) {
        var tentative = enCours.get(id);
        if (tentative == null || tentative.eleve()!=eleve) throw ErreurApi.introuvable("id");
        var sujet = tentative.sujet();
        var maintenant = horloge.instant();
        if (!sujet.echeance().isAfter(maintenant)) {
            enCours.remove(id);
            throw ErreurApi.conflit("QCM_EXPIRE","Le temps imparti est écoulé.","id");
        }
        var corrections = new ArrayList<Correction>();
        var restantes = new HashSet<>(reponses.keySet());
        int bonnes = 0;
        for (var c : tentative.corriges()) {
            Integer choix = reponses.get(c.question().id());
            restantes.remove(c.question().id());
            if (choix != null && (choix < 0 || choix >= c.question().choix().size())) {
                throw ErreurApi.refus("CHOIX_INVALIDE","Choix hors limites.","reponses");
            }
            boolean juste = choix!=null && choix==c.solution();
            if (juste) bonnes++;
            corrections.add(new Correction(c,choix,juste));
        }
        if (!restantes.isEmpty()) throw ErreurApi.refus("QUESTION_INVALIDE","Question absente du sujet.","reponses");
        int score = bonnes * 100 / corrections.size();
        var resultat = new Resultat(id,sujet.mode(),maintenant,score,score>=sujet.seuil(),List.copyOf(corrections));
        historique.computeIfAbsent(eleve, cle -> new ArrayList<>()).add(resultat);
        enCours.remove(id);
        return resultat;
    }

    synchronized List<Resultat> historique(long eleve) {
        return List.copyOf(historique.getOrDefault(eleve,List.of()));
    }

    synchronized List<BilanTheme> themes(long eleve) {
        var totaux = new TreeMap<String,Long>();
        var erreurs = new HashMap<String,Long>();
        for (var r : historique(eleve)) {
            for (var c : r.corrections()) {
                String theme = c.corrige().question().theme();
                totaux.merge(theme,1L,Long::sum);
                if (!c.juste()) erreurs.merge(theme,1L,Long::sum);
            }
        }
        return totaux.entrySet().stream().map(e -> {
            long nb = erreurs.getOrDefault(e.getKey(),0L);
            return new BilanTheme(e.getKey(),nb,e.getValue(),100.0*nb/e.getValue());
        }).sorted(Comparator.comparingDouble(BilanTheme::tauxErreur).reversed()).toList();
    }
}
