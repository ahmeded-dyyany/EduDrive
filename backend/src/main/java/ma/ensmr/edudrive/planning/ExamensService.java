package ma.ensmr.edudrive.planning;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

@Service
@Profile("p1")
@Transactional
class ExamensService {
    enum Mode { EXAMEN, THEMES_FAIBLES, ERREURS }
    record Question(long id, String theme, int difficulte, String enonce, List<String> choix, String image) {}
    record Corrige(Question question, int solution, String explication) {}
    record Parametres(int seuil, int secondesParQuestion) {}
    record Sujet(UUID id, Mode mode, Instant echeance, int seuil, List<Question> questions) {}
    record Correction(Corrige corrige, Integer reponse, boolean juste) {}
    record Resultat(UUID id, Mode mode, Instant date, int score, boolean reussi, List<Correction> corrections) {}
    record BilanTheme(String theme, long erreurs, long total, double tauxErreur) {}
    record Tentative(long eleve, Sujet sujet, List<Corrige> corriges) {}

    private final Clock horloge;
    private final List<Corrige> banque = new ArrayList<>();
    private final Map<UUID,Tentative> enCours = new HashMap<>();
    private final Map<Long,List<Resultat>> historique = new HashMap<>();
    private Parametres parametres = new Parametres(80,60);

    private final QcmPostgres stockage;

    ExamensService(Clock horloge) {
        this(horloge, Optional.empty());
    }

    @Autowired
    ExamensService(Clock horloge, Optional<QcmPostgres> stockage) {
        this.horloge = horloge;
        this.stockage = stockage.orElse(null);
    }

    synchronized Corrige ajouter(ExamensController.Nouvelle d) {
        var choix = d.choix().stream().map(String::strip).toList();
        if (d.solution() >= choix.size() || choix.stream().map(s -> s.toLowerCase(Locale.ROOT)).distinct().count() != choix.size()) {
            throw ErreurApi.refus("CORRIGE_INVALIDE","Vérifiez les choix distincts et l’index de solution.","solution");
        }
        var q = new Question(banque.size()+1L,d.theme().strip().toLowerCase(Locale.ROOT),d.difficulte(),
                d.enonce().strip(),choix,d.image());
        var corrige = new Corrige(q,d.solution(),d.explication().strip());
        if (stockage != null) return stockage.ajouter(corrige);
        banque.add(corrige);
        return corrige;
    }

    synchronized Parametres configurer(int seuil, int secondes) {
        var reglages = new Parametres(seuil, secondes);
        if (stockage != null) stockage.regler("qcm", reglages);
        else parametres = reglages;
        return reglages;
    }

    synchronized Sujet commencer(long eleve, ExamensController.Demande demande) {
        Instant maintenant = horloge.instant();
        if (stockage != null) stockage.verrouiller(eleve);
        else enCours.values().removeIf(t -> !t.sujet().echeance().isAfter(maintenant));
        if (tentative(eleve, null, maintenant).isPresent()) {
            throw ErreurApi.conflit("QCM_EN_COURS","Terminez le QCM en cours.",null);
        }
        Set<Long> erreurs = new HashSet<>();
        var resultats = historique(eleve);
        for (var resultat : resultats) {
            for (var c : resultat.corrections()) {
                if (c.juste()) erreurs.remove(c.corrige().question().id());
                else erreurs.add(c.corrige().question().id());
            }
        }
        var taux = new HashMap<String,Double>();
        themes(resultats).forEach(b -> taux.put(b.theme(), b.tauxErreur()));
        var candidats = new ArrayList<Corrige>();
        for (var corrige : stockage == null ? banque : stockage.banque()) {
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
        var parametres = stockage == null ? this.parametres : stockage.parametre("qcm", Parametres.class);
        var sujet = new Sujet(UUID.randomUUID(),demande.mode(),maintenant.plusSeconds((long)selection.size()
                * parametres.secondesParQuestion()),parametres.seuil(),selection.stream().map(Corrige::question).toList());
        var tentative = new Tentative(eleve, sujet, selection);
        if (stockage != null) stockage.commencer(tentative, maintenant);
        else enCours.put(sujet.id(), tentative);
        return sujet;
    }

    private Optional<Tentative> tentative(long eleve, UUID id, Instant maintenant) {
        if (stockage != null) return stockage.tentative(eleve, id, maintenant);
        if (id != null) return Optional.ofNullable(enCours.get(id)).filter(t -> t.eleve() == eleve);
        return enCours.values().stream().filter(t -> t.eleve() == eleve && t.sujet().echeance().isAfter(maintenant))
                .findFirst();
    }

    synchronized Sujet courant(long eleve) {
        return tentative(eleve, null, horloge.instant()).orElseThrow(() -> ErreurApi.introuvable("id")).sujet();
    }

    synchronized Resultat corriger(long eleve, UUID id, Map<Long,Integer> reponses) {
        if (stockage != null) stockage.verrouiller(eleve);
        var maintenant = horloge.instant();
        var tentative = tentative(eleve, id, maintenant).orElseThrow(() -> ErreurApi.introuvable("id"));
        var sujet = tentative.sujet();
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
        if (stockage != null) stockage.terminer(resultat);
        else {
            historique.computeIfAbsent(eleve, cle -> new ArrayList<>()).add(resultat);
            enCours.remove(id);
        }
        return resultat;
    }

    synchronized List<Resultat> historique(long eleve) {
        if (stockage != null) return stockage.historique(eleve);
        return List.copyOf(historique.getOrDefault(eleve,List.of()));
    }

    synchronized List<BilanTheme> themes(long eleve) {
        return themes(historique(eleve));
    }

    private List<BilanTheme> themes(List<Resultat> resultats) {
        var totaux = new TreeMap<String,Long>();
        var erreurs = new HashMap<String,Long>();
        for (var r : resultats) {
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
