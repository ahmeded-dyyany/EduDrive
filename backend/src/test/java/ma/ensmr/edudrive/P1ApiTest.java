package ma.ensmr.edudrive;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.apache.commons.codec.binary.Base32;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ma.ensmr.edudrive.auth.CanalVerification;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ActiveProfiles("p1")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"edudrive.totp-secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP", "edudrive.valideur-plages=SECRETAIRE",
                "edudrive.demarrage-rappels=3600000"})
class P1ApiTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ma.ensmr.edudrive.planning.Rappels rappels;
    @Autowired ObjectMapper json;
    @MockitoBean CanalVerification canal;
    @MockitoBean ma.ensmr.edudrive.auth.IdentiteGoogle google;
    @LocalServerPort int port;
    private RestClient client;

    @BeforeEach
    void initialiser() {
        jdbc.update("DELETE FROM p1_synchro");
        jdbc.update("UPDATE p1_lecon SET revision=0 WHERE id=700");
        jdbc.update("DELETE FROM p1_attente");
        jdbc.update("DELETE FROM p1_signalement");
        jdbc.update("DELETE FROM p1_message");
        jdbc.update("DELETE FROM p1_echeance");
        jdbc.update("DELETE FROM p1_alerte");
        jdbc.update("DELETE FROM p1_blanc");
        jdbc.update("DELETE FROM p1_candidat");
        jdbc.update("DELETE FROM p1_examen");
        jdbc.update("DELETE FROM p1_position");
        jdbc.update("DELETE FROM p1_consentement");
        jdbc.update("DELETE FROM p1_releve");
        jdbc.update("DELETE FROM p1_note_privee");
        jdbc.update("UPDATE p1_vehicule SET kilometrage=0, carburant=100");
        jdbc.update("DELETE FROM p1_plage");
        jdbc.update("DELETE FROM p1_journal");
        jdbc.update("DELETE FROM p1_rappel");
        jdbc.update("DELETE FROM p1_presence");
        jdbc.update("DELETE FROM p1_avis");
        jdbc.update("UPDATE p1_vehicule SET disponible=TRUE, etat='DISPONIBLE' WHERE id IN (301,302)");
        client = RestClient.create("http://localhost:" + port);
        jdbc.update("DELETE FROM p1_evaluation");
        jdbc.update("DELETE FROM p1_notification");
        jdbc.update("DELETE FROM p1_modification");
        jdbc.update("DELETE FROM p1_derogation");
        jdbc.update("DELETE FROM p1_mouvement WHERE lecon_id IS NULL OR lecon_id <> 700");
        jdbc.update("DELETE FROM p1_lecon WHERE id <> 700");
        jdbc.update("DELETE FROM p1_creneau WHERE id >= 1000");
        jdbc.update("DELETE FROM p1_forfait WHERE eleve_id > 1000");
        jdbc.update("UPDATE p1_lecon SET statut = 'CONFIRMEE', debut_reel = NULL, fin_reelle = NULL WHERE id = 700");
        jdbc.update("UPDATE p1_forfait SET solde = 120, fin_validite = CURRENT_DATE + 60 WHERE eleve_id IN (101,102)");
    }

    private record Reponse(int statut, JsonNode corps) {}

    private Reponse envoyer(HttpMethod methode, String chemin, String token, Object corps) {
        var requete = client.method(methode).uri(chemin);
        if (token != null) requete.headers(h -> h.setBearerAuth(token));
        if (corps != null) requete.body(corps);
        return requete.exchange((req, res) -> new Reponse(res.getStatusCode().value(),
                res.getStatusCode().value() == 204 ? null : json.readTree(res.getBody())));
    }

    private JsonNode verifier(Reponse r, int statut) {
        assertThat(r.statut()).as("HTTP %s, %s", r.statut(), r.corps() == null ? "" : r.corps().path("code")).isEqualTo(statut);
        return r.corps();
    }

    private JsonNode get(String chemin, String token, int statut) {
        return verifier(envoyer(HttpMethod.GET, chemin, token, null), statut);
    }

    private JsonNode post(String chemin, String token, Object corps, int statut) {
        return verifier(envoyer(HttpMethod.POST, chemin, token, corps), statut);
    }

    private Map<String, String> connexion(String compte) {
        return Map.of("contact", compte + "@demo.test", "motDePasse", "DemoEdu!26");
    }

    private String token(String compte) {
        return post("/auth/connexion", null, connexion(compte), 200).path("accessToken").asString();
    }

    private Map<String, Object> demande(int creneau, int moniteur, int vehicule, int minutes, String operation) {
        return Map.of("creneauId", creneau, "moniteurId", moniteur, "vehiculeId", vehicule,
                "dureeMinutes", minutes, "operationId", operation);
    }

    private Map<String, Object> premiere() {
        return demande(501, 201, 301, 60, "demo-a-01");
    }

    @Test
    void googleExigeLiaisonEtRespecteLeRoleLocal() {
        var demande = Map.of("idToken", "id-fictif");
        var liaison = Map.of("idToken", "id-fictif", "motDePasse", "DemoEdu!26");
        when(google.verifier("id-fictif")).thenReturn("sujet-google-1");
        post("/auth/google", null, demande, 401);
        post("/moi/google", null, liaison, 401);
        String eleve = token("eleve1");
        post("/moi/google", eleve, Map.of("idToken", "id-fictif", "motDePasse", "incorrect"), 401);
        post("/moi/google", eleve, liaison, 204);
        post("/moi/google", eleve, liaison, 204);
        post("/moi/google", token("eleve2"), liaison, 409);
        var session = post("/auth/google", null, demande, 200);
        assertThat(session.path("role").asString()).isEqualTo("ELEVE");
        get("/statistiques", session.path("accessToken").asString(), 403);
    }

    @Test
    void tropDeTentativesMemeContactNormalise() {
        for (int i = 0; i < 5; i++) {
            post("/auth/connexion", null, connexion("Inconnu"), 401);
        }
        assertThat(post("/auth/connexion", null, connexion("inconnu"), 429)
                .path("code").asString()).isEqualTo("TROP_DE_TENTATIVES");
        for (int i = 0; i < 3; i++) {
            post("/auth/mot-de-passe/oublie", null, Map.of("contact", "inconnu@demo.test"), 202);
        }
        post("/auth/mot-de-passe/oublie", null, Map.of("contact", "INCONNU@demo.test"), 429);
        verifyNoInteractions(canal);
    }

    @Test
    void lienUniqueRemplaceEtFermeLesSessions() {
        String contact = "lien+test@demo.test";
        var adresse = Map.of("contact", contact);
        post("/auth/inscription", null, Map.of("contact", contact, "nom", "Test", "motDePasse", "DemoEdu!26"), 201);
        var code = ArgumentCaptor.forClass(String.class);
        verify(canal).envoyer(eq(contact), eq("ACTIVATION"), code.capture());
        post("/auth/activation", null, Map.of("contact", contact, "code", code.getValue()), 204);
        var session = post("/auth/connexion", null, connexion("lien+test"), 200);
        post("/auth/mot-de-passe/oublie", null, adresse, 202);
        post("/auth/mot-de-passe/oublie", null, adresse, 202);
        var liens = ArgumentCaptor.forClass(String.class);
        verify(canal, times(2)).recuperer(eq(contact), code.capture(), liens.capture());
        String ancien = liens.getAllValues().getFirst().split("&jeton=")[1];
        String nouveau = liens.getValue().split("&jeton=")[1];
        assertThat(liens.getValue()).contains("#contact=lien%2Btest%40demo.test");
        assertThat(client.get().uri("/recuperation.html").retrieve().body(String.class)).contains("Nouveau mot de passe");
        String route = "/auth/mot-de-passe/reinitialisation";
        post(route, null, Map.of("contact", contact, "code", ancien, "motDePasse", "Encore!2026"), 401);
        var reset = Map.of("contact", contact, "code", nouveau, "motDePasse", "Encore!2026");
        post(route, null, reset, 204);
        post(route, null, reset, 401);
        post(route, null, Map.of("contact", contact, "code", code.getValue(), "motDePasse", "Encore!2026"), 401);
        get("/moi", session.path("accessToken").asString(), 401);
        post("/auth/renouvellement", null, Map.of("refreshToken", session.path("refreshToken").asString()), 401);
    }

    @Test
    void inscriptionActivationPuisReinitialisation() {
        String contact = "nouveau@demo.test";
        var inscription = Map.of("contact", contact, "nom", "Nadia", "motDePasse", "DemoEdu!26");
        post("/auth/inscription", null, Map.of("contact", contact, "nom", "Nadia", "motDePasse", "faible"), 422);
        post("/auth/inscription", null, Map.of("contact", "incorrect", "nom", "Nadia", "motDePasse", "DemoEdu!26"), 422);
        var envoi = post("/auth/inscription", null, inscription, 201);
        assertThat(envoi.has("code")).isFalse();
        post("/auth/inscription", null, inscription, 409);
        post("/auth/connexion", null, connexion("nouveau"), 401);
        var code = ArgumentCaptor.forClass(String.class);
        verify(canal).envoyer(eq(contact), eq("ACTIVATION"), code.capture());
        var activation = Map.of("contact", contact, "code", code.getValue());
        post("/auth/activation", null, activation, 204);
        post("/auth/activation", null, activation, 401);
        String ancien = token("nouveau");
        long id = get("/moi", ancien, 200).path("id").asLong();
        get("/moi/forfait", ancien, 422);
        String forfait = "/eleves/" + id + "/forfait";
        String secretaire = token("secretaire");
        post(forfait, ancien, Map.of("modeleId", 1), 403);
        post(forfait, secretaire, Map.of("modeleId", 1), 201);
        assertThat(get(forfait + "/mouvements", secretaire, 200).get(0).path("nature").asString())
                .isEqualTo("ATTRIBUTION");
        get(forfait + "/mouvements", ancien, 403);
        post(forfait, secretaire, Map.of("modeleId", 1), 409);
        assertThat(get("/moi/forfait", ancien, 200).path("soldeMinutes").asInt()).isEqualTo(120);
        post("/auth/mot-de-passe/oublie", null, Map.of("contact", contact), 202);
        var lien = ArgumentCaptor.forClass(String.class);
        verify(canal).recuperer(eq(contact), code.capture(), lien.capture());
        var changement = Map.of("contact", contact, "code", code.getValue(), "motDePasse", "Autre!2026");
        post("/auth/mot-de-passe/reinitialisation", null, changement, 204);
        post("/auth/mot-de-passe/reinitialisation", null, Map.of("contact", contact,
                "code", lien.getValue().split("&jeton=")[1], "motDePasse", "Encore!2026"), 401);
        post("/auth/mot-de-passe/reinitialisation", null, changement, 401);
        get("/moi", ancien, 401);
        post("/auth/connexion", null, connexion("nouveau"), 401);
        post("/auth/connexion", null, Map.of("contact", contact, "motDePasse", "Autre!2026"), 200);
    }

    @Test
    void telephoneNormaliseEtCodeBloqueApresCinqErreurs() {
        String numero = "+212600000001";
        post("/auth/inscription", null, Map.of("contact", "06 00 00 00 01", "nom", "Samir", "motDePasse", "DemoEdu!26"), 201);
        var code = ArgumentCaptor.forClass(String.class);
        verify(canal).envoyer(eq(numero), eq("ACTIVATION"), code.capture());
        String faux = code.getValue().equals("123456") ? "654321" : "123456";
        for (int i = 0; i < 5; i++) {
            post("/auth/activation", null, Map.of("contact", numero, "code", faux), 401);
        }
        post("/auth/activation", null, Map.of("contact", numero, "code", code.getValue()), 401);
        post("/auth/activation/renvoi", null, Map.of("contact", numero), 202);
        verify(canal, times(2)).envoyer(eq(numero), eq("ACTIVATION"), code.capture());
        post("/auth/activation", null, Map.of("contact", numero, "code", code.getValue()), 204);
        post("/auth/connexion", null, Map.of("contact", "0600000001", "motDePasse", "DemoEdu!26"), 200);
    }

    @Test
    void droitsEtIdentifiants() {
        get("/lecons", null, 401);
        get("/moi", "invalide", 401);
        post("/auth/connexion", null, connexion("suspendu"), 401);
        post("/auth/connexion", null, Map.of("contact", "eleve1@demo.test", "motDePasse", "incorrect"), 401);
        String eleve = token("eleve1");
        assertThat(get("/moi", eleve, 200).path("role").asString()).isEqualTo("ELEVE");
        get("/statistiques", eleve, 403);
        get("/eleves/soldes", eleve, 403);
        post("/lecons", token("secretaire"), premiere(), 403);
        post("/lecons", eleve, Map.of("eleveId", 102), 400);
    }

    @Test
    void renouvellementUniqueEtDeconnexion() {
        var session = post("/auth/connexion", null, connexion("eleve1"), 200);
        String refresh = session.path("refreshToken").asString();
        get("/moi", refresh, 401);
        var donnees = Map.of("refreshToken", refresh);
        String acces = post("/auth/renouvellement", null, donnees, 200).path("accessToken").asString();
        post("/auth/renouvellement", null, donnees, 401);
        get("/moi", acces, 200);
        post("/auth/deconnexion", acces, null, 204);
        get("/moi", acces, 401);
    }

    @Test
    void administrateurAvecSecondFacteur() throws Exception {
        var defi = post("/auth/connexion", null, connexion("admin"), 202);
        assertThat(defi.has("accessToken")).isFalse();
        String id = defi.path("defiId").asString();
        post("/auth/totp", null, Map.of("defiId", id, "code", "abc"), 400);
        var totp = new TimeBasedOneTimePasswordGenerator();
        var cle = new SecretKeySpec(new Base32().decode("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"), totp.getAlgorithm());
        String code = totp.generateOneTimePasswordString(cle, Instant.now());
        var saisie = Map.of("defiId", id, "code", code);
        String acces = post("/auth/totp", null, saisie, 200).path("accessToken").asString();
        post("/auth/totp", null, saisie, 401);
        get("/statistiques", acces, 200);
        verifierQcm(acces);
        verifierAdministration(acces);
        String rapport = client.get().uri("/statistiques/export.csv?debut=2000-01-01&fin=2099-01-01")
                .headers(h -> h.setBearerAuth(acces)).retrieve().body(String.class);
        assertThat(rapport).contains("minutes_reelles","700;");
        get("/lecons", acces, 403);
    }

    @Test
    void attenteAnnulationEtAccesParRole() {
        var a = token("eleve1");
        var b = token("eleve2");
        var secretaire = token("secretaire");
        long id = post("/lecons",a,premiere(),201).path("id").asLong();
        String annuler = "/lecons/" + id + "/annulation";
        get(annuler,b,403);
        assertThat(get(annuler,a,200).path("remboursementMinutes").asInt()).isEqualTo(60);
        assertThat(get("/moi/forfait",a,200).path("soldeMinutes").asInt()).isEqualTo(60);
        for (int i=0;i<2;i++) {
            assertThat(post("/creneaux/501/attente",b,null,200).path("position").asInt()).isOne();
        }
        get("/journal",secretaire,403);
        get("/lecons?debut=2027-03-01&fin=2027-02-01",a,422);
        assertThat(get("/lecons?statut=CONFIRMEE&eleveId=101",secretaire,200).size()).isOne();
        assertThat(get("/lecons?eleveId=101",b,200).size()).isZero();
        post(annuler,a,null,200);
        assertThat(get("/moi/notifications",b,200).size()).isOne();
        post("/lecons",b,premiere(),201);
        assertThat(get("/moi/forfait",a,200).path("soldeMinutes").asInt()).isEqualTo(120);
    }

    @Test
    void indisponibiliteApresRechercheEtReaffectationSansDebit() {
        var eleve = token("eleve1");
        var secretaire = token("secretaire");
        var moniteur = token("moniteur1");
        var debut = java.time.LocalDateTime.parse(get("/creneaux?moniteurId=201",eleve,200).get(0).path("debut").asString());
        var offre = Map.of("debut",debut.toString(),"type","Circuit","lieu","Circuit A","moniteurId",202,
                "vehiculeId",301,"dureeMinutes",60);
        post("/creneaux",eleve,offre,403);
        long id = post("/lecons",eleve,premiere(),201).path("id").asLong();
        post("/creneaux",secretaire,offre,409);
        String remplacement = "/creneaux?remplacementDe="+id;
        long cible = post(remplacement,secretaire,offre,201).path("id").asLong();
        post(remplacement,secretaire,offre,409);
        var plage = post("/plages",moniteur,Map.of("debut",debut.toString(),"fin",debut.plusHours(2).toString(),
                "disponible",false,"motif","Congé"),201);
        assertThat(plage.path("lecons").get(0).asLong()).isEqualTo(id);
        var route = "/plages/" + plage.path("plage").path("id").asLong() + "/decision";
        post(route,moniteur,Map.of("accepter",true),403);
        post(route,secretaire,Map.of("accepter",true),200);
        post(route,secretaire,Map.of("accepter",true),409);
        post("/lecons",token("eleve2"),demande(505,201,301,30,"indispo"),409);
        assertThat(get("/lecons/"+id+"/remplacements",secretaire,200).get(0).path("id").asLong()).isEqualTo(cible);
        var choix = Map.of("initialId",501,"creneauId",cible,"motif","Remplacement");
        post("/lecons/"+id+"/reaffectation",secretaire,choix,200);
        post("/lecons/"+id+"/reaffectation",secretaire,choix,409);
        assertThat(get("/lecons",moniteur,200).size()).isZero();
        assertThat(get("/moi/forfait",eleve,200).path("soldeMinutes").asInt()).isEqualTo(60);
        assertThat(post("/lecons",eleve,premiere(),200).path("id").asLong()).isEqualTo(id);
    }

    @Test
    void vehiculesFiltresEtPanne() {
        var secretaire = token("secretaire");
        var eleve = token("eleve1");
        String heure = get("/creneaux",eleve,200).get(0).path("debut").asString();
        var url = "/vehicules/disponibles?categorie=B&boite=MANUELLE&dureeMinutes=60&debut=" + heure;
        assertThat(get(url,secretaire,200).size()).isOne();
        post("/lecons",eleve,premiere(),201);
        assertThat(get(url,secretaire,200).size()).isZero();
        var panne = Map.of("etat","HORS_SERVICE","motif","Freins");
        post("/vehicules/301/etat",token("moniteur2"),panne,403);
        assertThat(post("/vehicules/301/etat",token("moniteur1"),panne,200).size()).isOne();
        post("/lecons",eleve,demande(505,201,301,30,"panne"),409);
    }

    @Test
    void presenceUniqueAvisEtHistorique() {
        var eleve = token("eleve3");
        var autre = token("eleve1");
        var moniteur = token("moniteur2");
        String base = "/lecons/700/";
        post(base+"qr",eleve,null,409);
        post(base+"demarrage",moniteur,null,200);
        post(base+"qr",autre,null,403);
        var qr = Map.of("code",post(base+"qr",eleve,null,200).path("code").asString());
        post(base+"presence",moniteur,qr,204);
        post(base+"presence",moniteur,qr,409);
        post(base+"qr",eleve,null,409);
        post(base+"fin",moniteur,null,200);
        post(base+"evaluations",moniteur,Map.of("competence","Freinage","niveau",3),201);
        assertThat(get("/eleves/104/progression",eleve,200).get(0).path("niveau").asInt()).isEqualTo(3);
        get("/eleves/104/progression",autre,403);
        assertThat(get("/moi/historique",eleve,200).get(0).path("evaluations").size()).isOne();
        var fichier = client.get().uri("/eleves/104/livret.pdf?leconId=700")
                .headers(h -> h.setBearerAuth(eleve)).retrieve().body(byte[].class);
        assertThat(fichier).startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        get("/eleves/104/livret.pdf",autre,403);
        assertThat(get("/creneaux/suggestions?moniteurId=201&lieu=Circuit%20A",eleve,200).size()).isPositive();
        var avis = Map.of("seance",4,"moniteur",5);
        post(base+"avis",autre,avis,403);
        post(base+"avis",eleve,Map.of("seance",0,"moniteur",5),400);
        post(base+"avis",eleve,avis,201);
        post(base+"avis",eleve,avis,409);
    }

    @Test
    void gpsSousConsentementRelevesEtNotesPrivees() {
        String a = token("eleve3"), m = token("moniteur2"), tiers = token("moniteur1");
        var point = Map.of("latitude",33.0,"longitude",-6.0);
        String base = "/lecons/700/";
        post(base+"consentement",a,Map.of("actif",true),409);
        post(base+"demarrage",m,null,200);
        post(base+"positions",m,point,403);
        post(base+"consentement",a,Map.of("actif",true),204);
        post(base+"positions",tiers,point,403);
        post(base+"positions",m,point,201);
        post(base+"positions",m,Map.of("latitude",33.001,"longitude",-6.0),201);
        assertThat(get(base+"trajet",a,200).path("distanceMetres").asInt()).isEqualTo(111);
        get(base+"trajet",token("secretaire"),403);
        post(base+"releves",m,Map.of("depart",true,"kilometrage",100,"carburant",80),200);
        post(base+"releves",m,Map.of("depart",false,"kilometrage",99,"carburant",70),409);
        assertThat(post(base+"releves",m,Map.of("depart",false,"kilometrage",130,"carburant",70),200)
                .path("distanceKm").asInt()).isEqualTo(30);
        post(base+"fin",m,null,200);
        post(base+"positions",m,point,409);
        post(base+"consentement",a,Map.of("actif",false),204);
        get(base+"trajet",m,403);
        post(base+"note-privee",m,Map.of("texte","test confidentiel"),204);
        get(base+"note-privee",a,403);
        get(base+"note-privee",tiers,403);
        get(base+"note-privee",m,200);
        assertThat(get("/eleves/104/livret",a,200).size()).isZero();
    }

    @Test
    void testSessionPratiqueEtSeuil() {
        String s = token("secretaire"), a = token("eleve3"), m = token("moniteur2");
        var debut = java.time.LocalDateTime.now().plusDays(5).withNano(0).toString();
        long id = post("/examens",s,Map.of("debut",debut,"lieu","Centre","capacite",1),201).path("id").asLong();
        String route = "/examens/"+id+"/candidats/104";
        post(route,a,null,403);
        post(route,s,null,422);
        post("/lecons/700/demarrage",m,null,200);
        post("/lecons/700/fin",m,null,200);
        post("/lecons/700/evaluations",m,Map.of("competence","Créneau","niveau",4),201);
        post("/lecons/700/examen-blanc",m,Map.of("fautes",1,"observations","Test","reussi",true),422);
        post("/lecons/700/examen-blanc",m,Map.of("fautes",0,"observations","Test","reussi",true),201);
        jdbc.update("UPDATE p1_lecon SET debut_reel=DATEADD('MINUTE',-1200,fin_reelle) WHERE id=700");
        assertThat(get("/moi/preparation",a,200).path("eligible").asBoolean()).isTrue();
        post(route,s,null,201);
        post(route,s,null,409);
        post(route+"/resultat",s,Map.of("admis",true),409);
        jdbc.update("UPDATE p1_examen SET debut = CURRENT_TIMESTAMP - INTERVAL '2' DAY");
        post(route+"/resultat",s,Map.of("admis",true),200);
        post(route+"/resultat",s,Map.of("admis",false),409);
    }

    private void verifierQcm(String admin) {
        var a = token("eleve1");
        var b = token("eleve2");
        var question = Map.of("theme","signalisation","difficulte",1,"enonce","Exemple de test",
                "choix",List.of("Choix A","Choix B"),"solution",1,"explication","Correction du test");
        post("/admin/qcm/questions",a,question,403);
        post("/admin/qcm/questions",admin,question,201);
        var sujet = post("/qcm",a,Map.of("mode","EXAMEN","nombre",1),201);
        assertThat(sujet.toString()).doesNotContain("solution","explication");
        String route = "/qcm/"+sujet.path("id").asString()+"/correction";
        var copie = Map.of("reponses",Map.of("1",0));
        post(route,b,copie,404);
        post(route,a,Map.of("reponses",Map.of("1",4)),422);
        assertThat(post(route,a,copie,200).path("score").asInt()).isZero();
        post(route,a,copie,404);
        assertThat(get("/qcm/historique",b,200).size()).isZero();
        assertThat(get("/qcm/themes",a,200).get(0).path("tauxErreur").asDouble()).isEqualTo(100);
        var reprise = post("/qcm",a,Map.of("mode","ERREURS","nombre",10),201);
        post("/qcm/"+reprise.path("id").asString()+"/correction",a,Map.of("reponses",Map.of("1",1)),200);
        post("/qcm",a,Map.of("mode","ERREURS","nombre",10),422);
    }

    @Test
    void synchronisationRejoueeEtConflitDeVersion() {
        String moniteur = token("moniteur2");
        String url = "/lecons/700/synchronisation";
        String date = get("/lecons",moniteur,200).get(0).path("debut").asString();
        var debut = Map.of("action","DEMARRAGE","revision",0,"dateLocale",date,"operationId","debut");
        var premier = post(url,moniteur,debut,200);
        assertThat(premier.path("revision").asLong()).isOne();
        assertThat(post(url,moniteur,debut,200).path("dejaAppliquee").asBoolean()).isTrue();
        post(url,moniteur,Map.of("action","FIN","revision",0,"dateLocale",date,"operationId","fin"),409);
        post(url,moniteur,Map.of("action","FIN","revision",1,"dateLocale",date,"operationId","debut"),409);
        post(url,moniteur,Map.of("action","FIN","revision",1,"dateLocale",date,"operationId","fin"),200);
        var evaluation = Map.of("action","EVALUATION","revision",2,"operationId","evaluation",
                "evaluation",Map.of("competence","Freinage","niveau",4));
        post(url,moniteur,evaluation,200);
        post(url,moniteur,evaluation,200);
        assertThat(get("/eleves/104/livret",moniteur,200).size()).isOne();
    }

    @Test
    void rappelsRecalculesEtSansDoublons() {
        var a = token("eleve1");
        var s = token("secretaire");
        long id = post("/lecons",a,premiere(),201).path("id").asLong();
        var maintenant = java.time.LocalDateTime.now(java.time.ZoneId.of("Africa/Casablanca"));
        var initial = jdbc.queryForObject("SELECT debut FROM p1_creneau WHERE id=501",java.time.LocalDateTime.class);
        try {
            jdbc.update("UPDATE p1_creneau SET debut=? WHERE id=501",maintenant.plusHours(7));
            rappels.notifier();
            rappels.notifier();
            assertThat(get("/moi/notifications",a,200).size()).isEqualTo(2);
            jdbc.update("UPDATE p1_creneau SET debut=? WHERE id=501",maintenant.plusMinutes(50));
            rappels.notifier();
            assertThat(get("/moi/notifications",a,200).size()).isEqualTo(3);
            post("/lecons/"+id+"/annulation-exceptionnelle",s,Map.of("motif","METEO"),200);
            rappels.notifier();
            assertThat(get("/moi/notifications",a,200).size()).isEqualTo(4);
        } finally {
            jdbc.update("UPDATE p1_creneau SET debut=? WHERE id=501",initial);
        }
    }

    @Test
    void communicationEtSignalements() {
        var eleve = token("eleve3");
        var m = token("moniteur2");
        var autre = token("eleve1");
        var s = token("secretaire");
        String fil="/lecons/700/messages";
        post(fil,eleve,Map.of("texte","Test"),204);
        get(fil,autre,403);
        assertThat(get(fil,m,200).size()).isOne();
        assertThat(get(fil,s,200).size()).isOne();
        var d = Map.of("nature","Voyant","description","Test","gravite","GRAVE");
        long id = post("/lecons/700/signalements",m,d,201).path("id").asLong();
        assertThat(get("/signalements",eleve,200).size()).isZero();
        String url="/signalements/"+id+"/avancer?statutInitial=";
        post(url+"DECLARE",eleve,null,403);
        post(url+"DECLARE",s,null,200);
        post(url+"DECLARE",s,null,409);
        post(url+"PRIS_EN_CHARGE",s,null,200);
        post("/annonces",s,Map.of("destinataires",List.of(101,102),"message","Test"),204);
        assertThat(get("/moi/notifications",autre,200).size()).isOne();
    }

    private void verifierAdministration(String admin) {
        var session = token("eleve2");
        var motif = Map.of("motif","Contrôle du compte");
        post("/admin/comptes/102/suspension",admin,motif,204);
        get("/moi",session,401);
        post("/admin/comptes/102/reactivation",admin,motif,204);
        get("/moi",session,401);
        get("/moi",token("eleve2"),200);
        String url="/vehicules/301/echeances";
        post(url,admin,Map.of("nature","VIDANGE","dateLimite","2000-01-01"),200);
        post("/lecons",token("eleve1"),premiere(),409);
        var etat=Map.of("etat","DISPONIBLE","motif","Vidange effectuée");
        post("/vehicules/301/etat",admin,etat,409);
        post(url,admin,Map.of("nature","VIDANGE","kmLimite",10000),200);
        post("/vehicules/301/etat",admin,etat,200);
        assertThat(get("/journal?taille=2",admin,200).size()).isEqualTo(2);
    }

    @Test
    void reservationEtVisibiliteParRole() {
        String eleve = token("eleve1");
        var creneaux = get("/creneaux?moniteurId=201&dureeMinutes=60", eleve, 200);
        assertThat(creneaux.size()).isEqualTo(2);
        var confirmation = post("/lecons", eleve, premiere(), 201);
        assertThat(confirmation.path("soldeMinutes").asInt()).isEqualTo(60);
        assertThat(post("/lecons", eleve, premiere(), 200)).isEqualTo(confirmation);
        assertThat(get("/lecons", eleve, 200).size()).isEqualTo(1);
        assertThat(get("/lecons", token("eleve2"), 200).size()).isZero();
        var planningMoniteur = get("/lecons", token("moniteur2"), 200);
        assertThat(planningMoniteur.size()).isEqualTo(1);
        assertThat(planningMoniteur.get(0).path("id").asInt()).isEqualTo(700);
        assertThat(get("/lecons", token("moniteur1"), 200).size()).isEqualTo(1);
        String secretariat = token("secretaire");
        assertThat(get("/lecons?vehiculeId=301", secretariat, 200).size()).isEqualTo(1);
        assertThat(get("/eleves/soldes", secretariat, 200).get(0).path("soldeMinutes").asInt()).isEqualTo(60);
        assertThat(get("/vehicules/disponibles", secretariat, 200).size()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM p1_mouvement WHERE lecon_id <> 700", Integer.class)).isEqualTo(1);
    }

    @Test
    void conflitsEtLimites() {
        String a = token("eleve1");
        String b = token("eleve2");
        post("/lecons", a, demande(507, 201, 301, 60, "court"), 422);
        post("/lecons", a, demande(508, 201, 303, 60, "panne"), 409);
        post("/lecons", a, demande(501, 201, 301, 45, "duree"), 422);
        post("/lecons", a, premiere(), 201);
        assertThat(post("/lecons", b, demande(509, 202, 301, 30, "partiel"), 409).path("code").asString())
                .isEqualTo("VEHICULE_OCCUPE");
        assertThat(post("/lecons", b, demande(503, 201, 302, 60, "moniteur"), 409).path("code").asString())
                .isEqualTo("MONITEUR_OCCUPE");
        assertThat(post("/lecons", a, demande(504, 202, 302, 60, "eleve"), 409).path("code").asString())
                .isEqualTo("ELEVE_OCCUPE");
        post("/lecons", a, demande(505, 201, 301, 30, "demo-a-01"), 409);
        post("/lecons", a, demande(505, 201, 301, 30, "suivante"), 201);
        assertThat(post("/lecons", a, demande(506, 202, 302, 90, "solde"), 422).path("code").asString())
                .isEqualTo("SOLDE_INSUFFISANT");
        assertThat(get("/moi/forfait", a, 200).path("soldeMinutes").asInt()).isEqualTo(30);
        jdbc.update("UPDATE p1_forfait SET fin_validite = CURRENT_DATE WHERE eleve_id = 102");
        post("/lecons", b, demande(506, 202, 302, 90, "expire"), 422);
    }

    @Test
    void deuxConfirmationsConcurrentesUnSeulDebit() throws Exception {
        String a = token("eleve1");
        String b = token("eleve2");
        var depart = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var premier = pool.submit(() -> {
                depart.await(5, TimeUnit.SECONDS);
                return envoyer(HttpMethod.POST, "/lecons", a, premiere());
            });
            var second = pool.submit(() -> {
                depart.await(5, TimeUnit.SECONDS);
                return envoyer(HttpMethod.POST, "/lecons", b, demande(502, 202, 301, 60, "demo-b-01"));
            });
            var resultats = List.of(premier.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(resultats).extracting(Reponse::statut).containsExactlyInAnyOrder(201, 409);
            assertThat(resultats.stream().filter(r -> r.statut() == 409).findFirst().orElseThrow()
                    .corps().path("code").asString()).isEqualTo("VEHICULE_OCCUPE");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM p1_lecon WHERE id <> 700", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT minutes FROM p1_mouvement WHERE lecon_id <> 700", Integer.class)).containsExactly(-60);
        assertThat(jdbc.queryForList("SELECT solde FROM p1_forfait WHERE eleve_id IN (101,102)", Integer.class))
                .containsExactlyInAnyOrder(60, 120);
    }

    @Test
    void echecDuDebitAnnuleLaCreationDeLaLecon() {
        String eleve = token("eleve1");
        // Provoquer une erreur SQL après l'insertion de la leçon, sur la base de test uniquement.
        jdbc.execute("ALTER TABLE p1_mouvement ADD CONSTRAINT test_debit CHECK (lecon_id = 700)");
        try {
            var erreur = post("/lecons", eleve, premiere(), 500);
            assertThat(erreur.path("code").asString()).isEqualTo("ERREUR_PERSISTANCE");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM p1_lecon WHERE eleve_id = 101", Integer.class))
                    .isZero();
            assertThat(jdbc.queryForObject("SELECT solde FROM p1_forfait WHERE eleve_id = 101", Integer.class))
                    .isEqualTo(120);
        } finally {
            jdbc.execute("ALTER TABLE p1_mouvement DROP CONSTRAINT test_debit");
        }
    }

    @Test
    void ajusterEtProlongerAvecTrace() {
        String secretaire = token("secretaire");
        String eleve = token("eleve1");
        String forfait = "/eleves/101/forfait";
        get("/forfaits/modeles", secretaire, 200);
        post(forfait + "/ajustements", eleve, Map.of("minutes", 30, "motif", "Test"), 403);
        post(forfait + "/ajustements", secretaire, Map.of("minutes", 30), 400);
        post(forfait + "/ajustements", secretaire, Map.of("minutes", -150, "motif", "Erreur"), 422);
        post(forfait + "/ajustements", secretaire, Map.of("minutes", 30, "motif", "Correction"), 200);
        post(forfait + "/prolongation", secretaire, Map.of("finValidite", "2020-01-01", "motif", "Erreur"), 422);
        String date = java.time.LocalDate.now().plusDays(90).toString();
        post(forfait + "/prolongation", secretaire, Map.of("finValidite", date, "motif", "Congé"), 200);
        var solde = get("/moi/forfait", eleve, 200);
        assertThat(solde.path("soldeMinutes").asInt()).isEqualTo(150);
        assertThat(solde.path("finValidite").asString()).isEqualTo(date);
        var historique = get("/moi/forfait/mouvements", eleve, 200);
        assertThat(historique.size()).isEqualTo(2);
        assertThat(historique.get(1).path("auteurId").asInt()).isEqualTo(401);
        assertThat(historique.get(1).path("motif").asString()).isEqualTo("Correction");
    }

    @Test
    void derogationLimiteeAUneReservation() {
        String eleve = token("eleve1");
        String secretaire = token("secretaire");
        post("/lecons", eleve, premiere(), 201);
        var prochaine = demande(506, 202, 302, 90, "exception");
        post("/lecons", eleve, prochaine, 422);
        var autorisation = Map.of("creneauId", 506, "operationId", "exception", "motif", "Accord exceptionnel");
        post("/eleves/101/derogations", eleve, autorisation, 403);
        var decision = post("/eleves/101/derogations", secretaire, autorisation, 201);
        assertThat(decision.path("manqueMinutes").asInt()).isEqualTo(30);
        post("/lecons", eleve, demande(505, 201, 301, 30, "exception"), 409);
        post("/lecons", eleve, demande(506, 202, 302, 90, "autre"), 422);
        assertThat(post("/lecons", eleve, prochaine, 201).path("soldeMinutes").asInt()).isEqualTo(-30);
        post("/lecons", eleve, prochaine, 200);
        post("/lecons", eleve, demande(505, 201, 301, 30, "nouvelle"), 422);
        assertThat(get("/eleves/soldes?epuises=true", secretaire, 200).size()).isEqualTo(1);
        assertThat(get("/moi/forfait/mouvements", eleve, 200).size()).isEqualTo(2);
    }

    @Test
    void reportEtHistoriqueSansDoubleDebit() {
        String eleve = token("eleve1");
        long id = post("/lecons", eleve, premiere(), 201).path("id").asLong();
        var changement = Map.of("creneauId", 505, "motif", "Séance plus courte");
        var report = post("/lecons/" + id + "/report", eleve, changement, 201);
        assertThat(report.path("statut").asString()).isEqualTo("ACCEPTEE");
        assertThat(get("/moi/forfait", eleve, 200).path("soldeMinutes").asInt()).isEqualTo(90);
        var historique = get("/moi/forfait/mouvements", eleve, 200);
        assertThat(historique.size()).isEqualTo(2);
        assertThat(historique.get(0).path("minutes").asInt()).isEqualTo(30);
        assertThat(historique.get(1).path("minutes").asInt()).isEqualTo(-60);
        assertThat(post("/lecons", eleve, premiere(), 200).path("id").asLong()).isEqualTo(id);
        assertThat(get("/moi/notifications", eleve, 200).size()).isEqualTo(1);
        assertThat(get("/moi/notifications", token("eleve2"), 200).size()).isZero();
        post("/lecons/" + id + "/annulation", eleve, null, 200);
        assertThat(get("/moi/forfait", eleve, 200).path("soldeMinutes").asInt()).isEqualTo(120);
    }

    @Test
    void arbitrageEtConflitAuMomentDeLaDecision() {
        String eleve = token("eleve1");
        String autre = token("eleve2");
        String secretaire = token("secretaire");
        long id = post("/lecons", eleve, premiere(), 201).path("id").asLong();
        String chemin = "/lecons/" + id + "/modifications";
        var demande = Map.of("creneauId", 505, "motif", "Changement de disponibilité");
        post(chemin, autre, demande, 403);
        var modification = post(chemin, token("moniteur1"), demande, 201);
        assertThat(modification.path("statut").asString()).isEqualTo("EN_ATTENTE");
        String suivi = "/modifications/" + modification.path("id").asLong();
        get(suivi, autre, 403);
        get(suivi, secretaire, 200);
        post(chemin, eleve, demande, 409);
        var accepter = Map.of("decision", "ACCEPTEE", "reponse", "Accord");
        post(suivi + "/decision", eleve, accepter, 403);
        post("/lecons", autre, demande(505, 201, 301, 30, "autre"), 201);
        post(suivi + "/decision", secretaire, accepter, 409);
        assertThat(get(suivi, secretaire, 200).path("statut").asString()).isEqualTo("EN_ATTENTE");
        post(suivi + "/decision", secretaire, Map.of("decision", "REFUSEE", "reponse", "Créneau pris"), 200);
        post(suivi + "/decision", secretaire, accepter, 409);
        assertThat(get("/lecons", eleve, 200).get(0).path("dureeMinutes").asInt()).isEqualTo(60);
        assertThat(get("/moi/forfait", eleve, 200).path("soldeMinutes").asInt()).isEqualTo(60);
    }

    @Test
    void reportTardifEtContreProposition() {
        String eleve = token("eleve1");
        String secretaire = token("secretaire");
        long id = post("/lecons", eleve, premiere(), 201).path("id").asLong();
        jdbc.update("UPDATE p1_creneau SET debut = CURRENT_TIMESTAMP + INTERVAL '4' HOUR WHERE id = 501");
        try {
            var demande = post("/lecons/" + id + "/report", eleve, Map.of("creneauId", 505, "motif", "Empêchement"), 201);
            assertThat(demande.path("statut").asString()).isEqualTo("EN_ATTENTE");
            String chemin = "/modifications/" + demande.path("id").asLong();
            post(chemin + "/decision", secretaire,
                    Map.of("decision", "PROPOSEE", "creneauId", 506, "reponse", "Disponible à midi"), 200);
            assertThat(get("/moi/forfait", eleve, 200).path("soldeMinutes").asInt()).isEqualTo(60);
            post(chemin + "/reponse", token("eleve2"), Map.of("accepter", true), 403);
            post(chemin + "/reponse", eleve, Map.of("accepter", true), 200);
            assertThat(get("/moi/forfait", eleve, 200).path("soldeMinutes").asInt()).isEqualTo(30);
            assertThat(get("/lecons", eleve, 200).get(0).path("moniteurId").asInt()).isEqualTo(202);
            assertThat(get("/moi/notifications", token("moniteur2"), 200).size()).isEqualTo(1);
        } finally {
            jdbc.update("UPDATE p1_creneau SET debut = DATEADD('HOUR', 10, CAST(CURRENT_DATE + 3 AS TIMESTAMP)) WHERE id = 501");
        }
    }

    @Test
    void annulationTardiveEtExceptionMeteo() {
        String eleve = token("eleve1");
        String autre = token("eleve2");
        long id = post("/lecons", eleve, premiere(), 201).path("id").asLong();
        long id2 = post("/lecons", autre, demande(504, 202, 302, 60, "autre"), 201).path("id").asLong();
        jdbc.update("UPDATE p1_creneau SET debut = CURRENT_TIMESTAMP + INTERVAL '4' HOUR WHERE id IN (501,504)");
        try {
            var motif = Map.of("motif", "METEO");
            String chemin = "/lecons/" + id + "/annulation-exceptionnelle";
            post(chemin, eleve, motif, 403);
            assertThat(post(chemin, token("secretaire"), motif, 200).path("soldeMinutes").asInt()).isEqualTo(120);
            assertThat(post("/lecons/" + id2 + "/annulation", autre, null, 200).path("soldeMinutes").asInt()).isEqualTo(60);
        } finally {
            jdbc.update("UPDATE p1_creneau SET debut = DATEADD('HOUR', 10, CAST(CURRENT_DATE + 3 AS TIMESTAMP)) WHERE id IN (501,504)");
        }
    }

    @Test
    void annulationEtRestitutionUneSeuleFois() {
        String eleve = token("eleve1");
        String chemin = "/lecons/" + post("/lecons", eleve, premiere(), 201).path("id").asLong();
        post(chemin + "/annulation", token("eleve2"), null, 403);
        assertThat(post(chemin + "/annulation", eleve, null, 200).path("soldeMinutes").asInt()).isEqualTo(120);
        post(chemin + "/annulation", eleve, null, 409);
        post(chemin + "/demarrage", token("moniteur1"), null, 409);
        post("/lecons", token("eleve2"), premiere(), 201);
    }

    @Test
    void cycleEtLivret() {
        String eleve = token("eleve3");
        String moniteur = token("moniteur2");
        String chemin = "/lecons/700";
        post(chemin + "/demarrage", token("moniteur1"), null, 403);
        long future = post("/lecons", token("eleve1"), premiere(), 201).path("id").asLong();
        post("/lecons/" + future + "/demarrage", token("moniteur1"), null, 422);
        post(chemin + "/fin", moniteur, null, 409);
        post(chemin + "/demarrage", moniteur, null, 200);
        post(chemin + "/fin", moniteur, null, 200);
        var note = Map.of("competence", "Freinage", "niveau", 4);
        post(chemin + "/evaluations", moniteur, Map.of("competence", "Freinage", "niveau", 5), 400);
        post(chemin + "/evaluations", moniteur, note, 201);
        post(chemin + "/evaluations", moniteur, note, 409);
        assertThat(get("/eleves/104/livret", eleve, 200).get(0).path("niveau").asInt()).isEqualTo(4);
        get("/eleves/104/livret", token("eleve2"), 403);
        get("/eleves/104/livret", token("moniteur1"), 403);
    }

    @Test
    void documentationOpenApi() {
        JsonNode spec = get("/v3/api-docs", null, 200);
        assertThat(spec.path("paths").path("/lecons").has("post")).isTrue();
        assertThat(spec.path("components").path("securitySchemes").has("bearerAuth")).isTrue();
        assertThat(client.get().uri("/swagger-ui/index.html").retrieve().toEntity(String.class).getBody())
                .contains("Swagger UI");
    }

    @Test
    void absenceSansDeuxiemeDebit() {
        String moniteur = token("moniteur2");
        post("/lecons/700/absence", moniteur, null, 200);
        post("/lecons/700/absence", moniteur, null, 409);
        assertThat(get("/moi/forfait", token("eleve3"), 200).path("soldeMinutes").asInt()).isEqualTo(60);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM p1_mouvement WHERE lecon_id = 700", Integer.class))
                .isEqualTo(1);
    }
}
