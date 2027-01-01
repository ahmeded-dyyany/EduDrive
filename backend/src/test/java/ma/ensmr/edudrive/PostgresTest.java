package ma.ensmr.edudrive;

import ma.ensmr.edudrive.planning.Planning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("postgres")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"edudrive.valideur-plages=SECRETAIRE", "edudrive.demarrage-rappels=3600000", "edudrive.totp-secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
                "edudrive.smtp=true", "edudrive.expediteur=ecole@demo.test"})
class PostgresTest {
    @Container
    static final PostgreSQLContainer base = new PostgreSQLContainer("postgres:16-alpine");
    static final String motDePasse = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry props) {
        props.add("spring.datasource.url", base::getJdbcUrl);
        props.add("spring.datasource.username", base::getUsername);
        props.add("spring.datasource.password", base::getPassword);
        props.add("EDUDRIVE_DEMO_LOCATION", () -> ",classpath:db/demo");
        props.add("EDUDRIVE_DEMO_PASSWORD", () -> motDePasse);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired Planning planning;
    @Autowired ma.ensmr.edudrive.planning.Relances relances;
    @org.springframework.test.context.bean.override.mockito.MockitoBean org.springframework.mail.javamail.JavaMailSender mail;
    @Autowired org.springframework.transaction.support.TransactionTemplate transaction;
    @Autowired ObjectMapper json;
    RestClient client;
    String jeton;

    record Reponse(int statut, JsonNode corps) {}

    @BeforeEach
    void initialiser() throws SQLException {
        // Toutes les réinitialisations doivent rester dans le conteneur éphémère.
        try (var connexion = jdbc.getDataSource().getConnection()) {
            assertThat(connexion.getMetaData().getURL()).isEqualTo(base.getJdbcUrl());
        }
        assertThat(jdbc.queryForObject("select current_database()", String.class)).isEqualTo(base.getDatabaseName());
        transaction.executeWithoutResult(status -> {
            jdbc.update("delete from position_gps");
            jdbc.update("delete from urgence_seance");
            jdbc.update("delete from vehicule where immatriculation='TEST-001'");
            jdbc.update("delete from bilan_signe");
            jdbc.update("delete from message where lecon_id is not null");
            jdbc.update("delete from signalement");
            jdbc.update("delete from avis");
            jdbc.update("delete from evaluation where lecon_id <> 700");
            jdbc.update("delete from disponibilite");
            jdbc.update("delete from alerte");
            jdbc.update("delete from attente");
            jdbc.update("delete from synchronisation where utilisateur_id=201");
            jdbc.update("update vehicule set kilometrage=0, carburant=100 where id=301");
            jdbc.update("delete from suivi");
            jdbc.update("delete from notification");
            jdbc.update("delete from modification");
            jdbc.update("delete from mouvement where eleve_id in (101,102)");
            jdbc.update("delete from reservation where eleve_id in (101,102)");
            jdbc.update("delete from derogation where eleve_id in (101,102)");
            jdbc.update("delete from creneau where id=511 or id>=1001");
            jdbc.update("update forfait set solde = 120 where eleve_id in (101,102)");
        });
        client = RestClient.create("http://127.0.0.1:" + port);
        jeton = client.post().uri("/auth/connexion")
                .body(Map.of("contact", "eleve1@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class).path("accessToken").asString();
    }

    Reponse reserver(String operation) {
        return reserver(jeton, operation, 501, 201);
    }

    Reponse reserver(String token, String operation, int creneau, int moniteur) {
        return client.post().uri("/lecons").headers(h -> h.setBearerAuth(token))
                .body(Map.of("creneauId", creneau, "moniteurId", moniteur, "vehiculeId", 301,
                        "dureeMinutes", 60, "operationId", operation))
                .exchange((req, res) -> new Reponse(res.getStatusCode().value(), json.readTree(res.getBody())));
    }

    List<Reponse> simultanees(String a, String b) throws Exception {
        return simultanees(() -> reserver(a), () -> reserver(b));
    }

    List<Reponse> simultanees(java.util.concurrent.Callable<Reponse> a,
                              java.util.concurrent.Callable<Reponse> b) throws Exception {
        var depart = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var appels = List.of(a, b).stream().map(op -> pool.submit(() -> {
                depart.await(5, TimeUnit.SECONDS);
                return op.call();
            })).toList();
            return List.of(appels.get(0).get(15, TimeUnit.SECONDS), appels.get(1).get(15, TimeUnit.SECONDS));
        }
    }

    @Test
    void cycleAutomatiqueEtRejeu() {
        long id = reserver("cycle").corps().path("id").asLong();
        assertThat(reserver("cycle").statut()).isEqualTo(200);
        assertThat(jdbc.queryForList("select statut from historique_lecon where lecon_id=? order by id",String.class,id))
                .containsExactly("DEMANDEE","PLANIFIEE","CONFIRMEE");
        assertThat(jdbc.queryForMap("""
                SELECT auteur_id,host(ip) AS ip,avant->>'statut' AS ancien,apres->>'statut' AS nouveau
                FROM audit WHERE cible=? AND action='MODIFICATION_RESERVATION' ORDER BY id DESC LIMIT 1
                """,id)).containsEntry("auteur_id",101L).containsEntry("ip","127.0.0.1")
                .containsEntry("ancien","PLANIFIEE").containsEntry("nouveau","CONFIRMEE");
        assertThatThrownBy(() -> jdbc.update("update reservation set statut='DEMANDEE' where id=?",id))
                .isInstanceOf(DataAccessException.class);
        verifierDebit();
    }

    @Test
    void flashReserveAuxInvites() {
        jdbc.update("insert into parametre(cle,valeur) values ('delai_reservation','365')");
        try {
            assertThat(reserver("trop-tot").corps().path("code").asString()).isEqualTo("DELAI_INSUFFISANT");
            planning.inviter(101,501);
            assertThat(lire(jeton,"/moi/flash").get(0).path("creneauId").asLong()).isEqualTo(501);
            jdbc.update("update place_flash set expiration=now()-interval '1 second'");
            assertThat(reserver("expire").corps().path("code").asString()).isEqualTo("DELAI_INSUFFISANT");
            planning.inviter(101,501);
            assertThat(reserver("valide").statut()).isEqualTo(201);
            assertThat(lire(jeton,"/moi/flash").size()).isZero();
            verifierDebit();
        } finally {
            jdbc.update("delete from parametre where cle='delai_reservation'");
            jdbc.update("delete from place_flash");
        }
    }

    @Test
    void filDuDossierEtPreferences() {
        String secretaire = connexion("secretaire");
        var message = Map.of("texte","Pièce déposée");
        var creation = post(jeton,"/moi/messages-dossier",message);
        assertThat(creation.statut()).isEqualTo(200);
        var fil = lire(secretaire,"/dossiers/101/messages");
        var dernier = fil.get(fil.size()-1);
        assertThat(dernier.path("id")).isEqualTo(creation.corps().path("id"));
        assertThat(dernier.path("texte").asString()).isEqualTo("Pièce déposée");
        assertThat(post(connexion("eleve2"),"/dossiers/101/messages",message).statut()).isEqualTo(403);
        client.put().uri("/moi/preferences/types").headers(h -> h.setBearerAuth(jeton))
                .body(Map.of("famille","MESSAGE","actif",false)).retrieve().toBodilessEntity();
        assertThat(lire(jeton,"/moi/preferences/types").path("MESSAGE").asBoolean()).isFalse();
    }

    @Test
    void deuxForfaitsMemeVehicule() throws Exception {
        var autre = client.post().uri("/auth/connexion")
                .body(Map.of("contact", "eleve2@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class).path("accessToken").asString();
        var reponses = simultanees(() -> reserver("eleve-A"), () -> reserver(autre, "eleve-B", 502, 202));
        assertThat(reponses).extracting(Reponse::statut).containsExactlyInAnyOrder(201, 409);
        var refus = reponses.stream().filter(r -> r.statut() == 409).findFirst().orElseThrow();
        assertThat(refus.corps().path("code").asString()).isEqualTo("VEHICULE_OCCUPE");
        assertThat(jdbc.queryForList("select solde from forfait where eleve_id in (101,102)", Integer.class))
                .containsExactlyInAnyOrder(60, 120);
        assertThat(jdbc.queryForList("select minutes from mouvement where eleve_id in (101,102)", Integer.class))
                .containsExactly(-60);
    }

    void verifierDebit() {
        assertThat(jdbc.queryForList("select creneau_id from reservation where eleve_id=101", Long.class))
                .containsExactly(501L);
        assertThat(jdbc.queryForList("select minutes from mouvement where eleve_id=101 and nature='DEBIT'", Integer.class))
                .containsExactly(-60);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(60);
    }

    @Test
    void deuxIntentionsUnDebit() throws Exception {
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(120);
        assertThat(simultanees("operation-A", "operation-B")).extracting(Reponse::statut)
                .containsExactlyInAnyOrder(201, 409);
        verifierDebit();
    }

    @Test
    void repetitionSimultaneeEtRejeu() throws Exception {
        var resultats = simultanees("operation-C", "operation-C");
        assertThat(resultats).extracting(Reponse::statut).containsExactlyInAnyOrder(201, 200);
        assertThat(resultats.getFirst().corps()).isEqualTo(resultats.getLast().corps());
        assertThat(reserver("operation-C")).isEqualTo(new Reponse(200, resultats.getFirst().corps()));
        verifierDebit();
    }

    @Test
    void planningEtReport() {
        assertThat(reserver("operation-D").statut()).isEqualTo(201);
        var lecon = planning.agenda(101L, 201L, 301L, null).getFirst();
        var jour = lecon.creneau().debut().toLocalDate();
        assertThat(planning.totaux(jour, jour)).containsEntry(Planning.Statut.CONFIRMEE, 1L);
        var offres = planning.offres(101, jour.atStartOfDay(), jour, null, null, null);
        assertThat(offres).extracting(Planning.Creneau::id).contains(505L).doesNotContain(501L, 509L);
        client.post().uri("/lecons/{id}/report", lecon.id()).headers(h -> h.setBearerAuth(jeton))
                .body(Map.of("creneauId", 505, "motif", "Plus court")).retrieve().toBodilessEntity();
        var rejeu = reserver("operation-D");
        assertThat(rejeu.statut()).isEqualTo(200);
        assertThat(rejeu.corps().path("soldeMinutes").asInt()).isEqualTo(90);
        assertThat(planning.notifications(101)).hasSize(1);
    }

    @Test
    void contraintesDirectes() {
        assertThat(reserver("operation-E").statut()).isEqualTo(201);
        for (int c : List.of(504, 503, 509)) {
            int eleve = c == 504 ? 101 : 102;
            erreurSql("23P01", """
                    insert into reservation(eleve_id,creneau_id,creneau_reserve,operation_id,statut)
                    values (?,?,?,'autre','CONFIRMEE')
                    """, eleve, c, c);
        }
        erreurSql("23505", """
                insert into mouvement(eleve_id,lecon_id,nature,minutes)
                select eleve_id,id,'DEBIT',-60 from reservation where eleve_id=101
                """);
        verifierDebit();
    }

    void erreurSql(String etat, String sql, Object... args) {
        var e = catchThrowableOfType(DataAccessException.class, () -> jdbc.update(sql, args));
        assertThat(e).isNotNull();
        assertThat(((SQLException) e.getMostSpecificCause()).getSQLState()).isEqualTo(etat);
    }

    @Autowired ma.ensmr.edudrive.persistence.Flotte flotte;
    @Autowired ma.ensmr.edudrive.persistence.SuiviPedagogique pedagogie;
    @Autowired ma.ensmr.edudrive.auth.Comptes comptes;

    @Test
    void echecDebitAnnuleLaReservation() {
        jdbc.execute("alter table mouvement add constraint panne_test check (eleve_id <> 101)");
        try {
            assertThat(reserver("operation-F").statut()).isEqualTo(500);
            assertThat(planning.parOperation(101, "operation-F")).isEmpty();
            assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(120);
        } finally {
            jdbc.execute("alter table mouvement drop constraint panne_test");
        }
    }

    @Test
    void annulationLibereEtRejeuNeRecreePas() {
        var reponse = reserver("operation-G");
        assertThat(reponse.statut()).isEqualTo(201);
        var id = reponse.corps().path("id").asLong();
        client.post().uri("/lecons/{id}/annulation", id).headers(h -> h.setBearerAuth(jeton))
                .retrieve().toBodilessEntity();
        assertThat(reserver("operation-G").corps().path("statut").asString()).isEqualTo("ANNULEE");
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(120);
        assertThat(reserver("operation-H").statut()).isEqualTo(201);
        assertThat(planning.mouvements(101)).extracting(Planning.Mouvement::minutes)
                .containsExactly(-60, 60, -60);
    }

    @Test
    void flotteEtReferentiel() {
        assertThat(pedagogie.questions("Signalisation", 1)).hasSize(1);
        assertThat(jdbc.queryForObject("select count(distinct domaine) from competence", Integer.class)).isEqualTo(4);
        jdbc.update("insert into entretien(vehicule_id,nature,echeance) values(301,'controle',current_date-1)");
        try {
            assertThat(flotte.echeances(java.time.LocalDate.now())).hasSize(1);
            assertThat(planning.vehiculesDisponibles()).extracting(Planning.Vehicule::id).containsExactly(302L);
            assertThat(reserver("operation-I").statut()).isEqualTo(409);
        } finally {
            jdbc.update("delete from entretien where vehicule_id=301");
        }
    }

    @Test
    void historiqueForfaitSecretariat() {
        String secretaire = connexion("secretaire");
        String route = "/eleves/101/forfait/mouvements";
        assertThat(lire(secretaire,route).size()).isZero();
        assertThat(reserver("historique").statut()).isEqualTo(201);
        assertThat(post(secretaire,"/eleves/101/forfait/ajustements",
                Map.of("minutes",30,"motif","Correction")).statut()).isEqualTo(200);
        var historique = lire(secretaire,route);
        assertThat(historique.size()).isEqualTo(2);
        assertThat(historique.get(0).path("nature").asString()).isEqualTo("AJUSTEMENT");
        assertThat(historique.get(0).path("auteurId").asLong()).isEqualTo(401);
        assertThat(historique.get(0).path("minutes").asInt()).isEqualTo(30);
        assertThat(historique.get(1).path("nature").asString()).isEqualTo("DEBIT");
        assertThat(historique.get(1).path("minutes").asInt()).isEqualTo(-60);
        assertThat(historique).isEqualTo(lire(jeton,"/moi/forfait/mouvements"));
        assertThat(lire(secretaire,"/eleves/102/forfait/mouvements").size()).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit WHERE action='LECTURE_FORFAIT' AND cible=101
                AND auteur_id=401 AND ip IS NOT NULL
                """,Integer.class)).isEqualTo(2);
        for (String token : List.of(jeton,connexion("moniteur1"))) {
            assertThat(client.get().uri(route).headers(h -> h.setBearerAuth(token))
                    .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(403);
        }
        assertThat(client.get().uri("/eleves/99999/forfait/mouvements").headers(h -> h.setBearerAuth(secretaire))
                .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(404);
    }

    @Test
    void compteEtAttribution() {
        var u = comptes.inscrireEleve("nouveau@demo.test", "Test", comptes.parId(101).orElseThrow().motDePasseHache());
        assertThat(u.actif()).isFalse();
        comptes.activer(u.id());
        assertThat(jdbc.queryForObject("select count(*) from audit where action='MODIFICATION_UTILISATEUR' and cible=?",
                Integer.class,u.id())).isOne();
        assertThat(comptes.parContact("nouveau@demo.test").orElseThrow().actif()).isTrue();
        var secretaire = client.post().uri("/auth/connexion")
                .body(Map.of("contact", "secretaire@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class).path("accessToken").asString();
        client.post().uri("/eleves/{id}/forfait", u.id()).headers(h -> h.setBearerAuth(secretaire))
                .body(Map.of("modeleId", 1)).retrieve().toBodilessEntity();
        assertThat(planning.soldes(false, null)).extracting(Planning.Forfait::eleveId).contains(u.id());
        assertThat(jdbc.queryForObject("select modele_id from forfait where eleve_id=?", Long.class, u.id())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from audit where action='ATTRIBUTION'", Integer.class)).isEqualTo(1);
        var attribution = jdbc.queryForMap("""
                SELECT auteur_id,host(ip) AS ip,avant,apres->>'soldeMinutes' AS solde
                FROM audit WHERE action='ATTRIBUTION' AND (apres->>'eleveId')::bigint=?
                """,u.id());
        assertThat(attribution).containsEntry("auteur_id",401L).containsEntry("ip","127.0.0.1")
                .containsEntry("avant",null).containsEntry("solde","120");
        var ajustement = post(secretaire,"/eleves/"+u.id()+"/forfait/ajustements",
                Map.of("minutes",30,"motif","Correction de test"));
        assertThat(ajustement.statut()).isEqualTo(200);
        assertThat(jdbc.queryForMap("""
                SELECT auteur_id,host(ip) AS ip,avant->>'soldeMinutes' AS ancien,apres->>'soldeMinutes' AS nouveau
                FROM audit WHERE action='AJUSTEMENT' AND (apres->>'eleveId')::bigint=?
                """,u.id())).containsEntry("auteur_id",401L).containsEntry("ip","127.0.0.1")
                .containsEntry("ancien","120").containsEntry("nouveau","150");
    }

    @Test
    void cycleEtEvaluation() {
        var moniteur = client.post().uri("/auth/connexion")
                .body(Map.of("contact", "moniteur2@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class).path("accessToken").asString();
        for (String action : List.of("demarrage", "fin")) {
            client.post().uri("/lecons/700/" + action).headers(h -> h.setBearerAuth(moniteur))
                    .retrieve().toBodilessEntity();
        }
        client.post().uri("/lecons/700/evaluations").headers(h -> h.setBearerAuth(moniteur))
                .body(Map.of("competence", "Freinage", "niveau", 4)).retrieve().toBodilessEntity();
        assertThat(pedagogie.livret(104).getFirst().domaine()).isEqualTo("D1");
        assertThat(planning.evaluations(104).getFirst().niveau()).isEqualTo(4);
        var jour = planning.creneau(510).orElseThrow().debut().toLocalDate();
        assertThat(indicateurs.niveaux(jour,jour.plusDays(1)).getFirst().moyenne()).isEqualByComparingTo("4");
        jdbc.update("insert into examen(eleve_id,moniteur_id,nature,debut,admis) values(104,202,'PRATIQUE',?,true)",
                jour.atTime(12,0));
        assertThat(indicateurs.examens(jour,jour.plusDays(1)).getFirst().reussitePct()).isEqualByComparingTo("100");
        erreurSql("23514", "update reservation set statut='CONFIRMEE' where id=700");
    }

    @Autowired ma.ensmr.edudrive.persistence.Indicateurs indicateurs;
    @Autowired ma.ensmr.edudrive.persistence.Roles roles;
    @Autowired ma.ensmr.edudrive.persistence.Permissions permissions;
    @Autowired ma.ensmr.edudrive.persistence.JournalAudit journal;
    @Autowired ma.ensmr.edudrive.persistence.ListeAttente attente;
    @Autowired ma.ensmr.edudrive.persistence.Synchronisations synchronisations;
    @Autowired ma.ensmr.edudrive.persistence.Messagerie messages;
    @Autowired ma.ensmr.edudrive.persistence.Trajets trajets;

    private String connexion(String utilisateur) {
        return client.post().uri("/auth/connexion")
                .body(Map.of("contact", utilisateur + "@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class).path("accessToken").asString();
    }

    private Reponse post(String token, String chemin, Object corps) {
        var requete = client.post().uri(chemin);
        if (token != null) requete.headers(h -> h.setBearerAuth(token));
        if (corps != null) requete.body(corps);
        return requete.exchange((req, res) -> new Reponse(res.getStatusCode().value(), json.readTree(res.getBody())));
    }

    private Reponse choisir(String token, long id, String operation) {
        var c = planning.creneau(id).orElseThrow();
        return post(token, "/lecons", Map.of("operationId", operation, "creneauId", id,
                "moniteurId", c.moniteurId(), "vehiculeId", c.vehiculeId(), "dureeMinutes", c.dureeMinutes()));
    }

    private void coherent(long eleve) {
        assertThat(jdbc.queryForObject("""
                select f.solde = f.minutes_initiales + coalesce(sum(m.minutes),0)
                from forfait f left join mouvement m using(eleve_id) where f.eleve_id=? group by f.eleve_id
                """, Boolean.class, eleve)).isTrue();
    }

    @Test
    void forfaitInsuffisantDeuxHoraires() throws Exception {
        var resultats = simultanees(() -> choisir(jeton,501,"heure-A"), () -> choisir(jeton,506,"heure-B"));
        assertThat(resultats).extracting(Reponse::statut).containsExactlyInAnyOrder(201,422);
        assertThat(resultats.stream().filter(r -> r.statut()==422).findFirst().orElseThrow().corps()
                .path("code").asString()).isEqualTo("SOLDE_INSUFFISANT");
        assertThat(planning.mouvements(101)).hasSize(1);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isIn(30,60);
        coherent(101);
    }

    @Test
    void reportContreReservation() throws Exception {
        long id = reserver("origine").corps().path("id").asLong();
        String second = connexion("eleve2");
        var resultats = simultanees(() -> post(jeton,"/lecons/"+id+"/report",
                Map.of("creneauId",505,"motif","Concurrence")), () -> choisir(second,505,"cible"));
        assertThat(resultats).extracting(Reponse::statut).containsExactlyInAnyOrder(201,409);
        assertThat(jdbc.queryForObject("select count(*) from reservation where creneau_id=505", Integer.class)).isOne();
        boolean reporte = resultats.getFirst().statut()==201;
        assertThat(planning.lecon(id).orElseThrow().creneau().id()).isEqualTo(reporte ? 505 : 501);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(reporte ? 90 : 60);
        assertThat(planning.forfait(102).orElseThrow().soldeMinutes()).isEqualTo(reporte ? 120 : 90);
        coherent(101);
        coherent(102);
    }

    @Test
    void doubleAnnulation() throws Exception {
        long id = reserver("annuler").corps().path("id").asLong();
        String chemin = "/lecons/"+id+"/annulation";
        assertThat(simultanees(() -> post(jeton,chemin,null), () -> post(jeton,chemin,null)))
                .extracting(Reponse::statut).containsExactlyInAnyOrder(200,409);
        assertThat(planning.mouvements(101)).extracting(Planning.Mouvement::minutes).containsExactly(60,-60);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(120);
    }

    @Test
    void derogationLimiteeALoperation() {
        assertThat(reserver("premiere").statut()).isEqualTo(201);
        assertThat(choisir(jeton,506,"sans").statut()).isEqualTo(422);
        assertThat(post(connexion("secretaire"),"/eleves/101/derogations",
                Map.of("operationId","accord","creneauId",506,"motif","Autorisation")).statut()).isEqualTo(201);
        assertThat(choisir(jeton,506,"autre").statut()).isEqualTo(422);
        var accord = choisir(jeton,506,"accord");
        assertThat(accord.statut()).isEqualTo(201);
        assertThat(choisir(jeton,506,"accord").statut()).isEqualTo(200);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(-30);
        coherent(101);
        erreurSql("23514","delete from derogation where eleve_id=101 and operation_id='accord'");
        assertThat(post(jeton,"/lecons/"+accord.corps().path("id").asLong()+"/annulation",null).statut()).isEqualTo(200);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(60);
    }

    @Test
    void refusEcrituresIncompletes() {
        erreurSql("23514","update forfait set solde=1 where eleve_id=101");
        erreurSql("23514","insert into reservation(eleve_id,creneau_id,creneau_reserve,operation_id,statut) " +
                "values (101,501,501,'orpheline','CONFIRMEE')");
        erreurSql("23514","insert into mouvement(eleve_id,nature,minutes,auteur_id,motif) " +
                "values(101,'AJUSTEMENT',5,401,'isolé')");
        erreurSql("23514","insert into mouvement(eleve_id,nature,minutes,auteur_id,motif) " +
                "values(101,'AJUSTEMENT',-130,401,'dépassement')");
        assertThat(planning.parOperation(101,"orpheline")).isEmpty();
        assertThat(planning.mouvements(101)).isEmpty();
        coherent(101);
    }

    @Test
    void lieuPartageCapaciteUne() throws Exception {
        jdbc.update("update lieu set capacite=1 where nom='Circuit A'");
        jdbc.update("insert into creneau select 511,debut,60,type_lecon,202,302,lieu,true from creneau where id=501");
        try {
            String autre = connexion("eleve2");
            var resultats = simultanees(() -> reserver("siteA"), () -> choisir(autre,511,"siteB"));
            assertThat(resultats).extracting(Reponse::statut).containsExactlyInAnyOrder(201,409);
            var date = planning.creneau(501).orElseThrow().debut().toLocalDate();
            assertThat(planning.offres(104,date.atStartOfDay(),date,null,null,null))
                    .extracting(Planning.Creneau::id).doesNotContain(501L,511L).contains(505L);
            coherent(101);
            coherent(102);
        } finally {
            jdbc.update("update lieu set capacite=null where nom='Circuit A'");
        }
    }

    @Test
    void respecteCapaciteConfigureeEtDisponibilites() {
        jdbc.update("update lieu set capacite=2 where nom='Circuit A'");
        jdbc.update("insert into creneau select 511,debut,60,type_lecon,202,302,lieu,true from creneau where id=501");
        try {
            assertThat(reserver("premiere-piste").statut()).isEqualTo(201);
            String autre = connexion("eleve2");
            assertThat(choisir(autre,511,"seconde-piste").statut()).isEqualTo(201);
            assertThat(planning.forfait(102).orElseThrow().soldeMinutes()).isEqualTo(60);
            assertThat(planning.agenda(null,null,null,planning.creneau(501).orElseThrow().debut().toLocalDate())).hasSize(2);
        } finally {
            jdbc.update("update lieu set capacite=null where nom='Circuit A'");
        }
    }

    @Test
    void occupationRespecteLaFlotteEtLesAlternatives() {
        var heure = planning.creneau(501).orElseThrow().debut();
        var horsService = planning.creneau(508).orElseThrow().debut();
        var indisponibles = indicateurs.occupation(horsService,horsService.plusHours(1));
        assertThat(indisponibles).hasSize(2).allSatisfy(r -> {
            assertThat(r.offertes()).isZero();
            assertThat(r.disponibles()).isZero();
            assertThat(r.occupationPct()).isNull();
        });
        jdbc.update("insert into incident(vehicule_id,auteur_id,description,grave,statut) " +
                "values(301,201,'Occupation',true,'DECLARE')");
        try {
            var ressources = indicateurs.occupation(heure,heure.plusHours(1));
            assertThat(ressources).hasSize(4).allSatisfy(r -> {
                // 503 et 504 restent disponibles sur le véhicule 302.
                assertThat(r.offertes()).isEqualByComparingTo(r.identifiant()==301 ? "0" : "60");
            });
            assertThat(planning.creneau(501).orElseThrow().disponible()).isFalse();
            assertThat(planning.creneau(503).orElseThrow().disponible()).isTrue();
        } finally {
            jdbc.update("delete from incident where description='Occupation'");
        }
    }

    @Test
    void indicateursConformesAuPlanning() {
        assertThat(reserver("tableau").statut()).isEqualTo(201);
        var debut = planning.creneau(501).orElseThrow().debut();
        var jour = debut.toLocalDate();
        var fin = jour.plusDays(1);
        var bilan = indicateurs.bilan(jour,fin);
        assertThat(bilan.lecons()).isEqualTo(planning.agenda(null,null,null,jour).size()).isOne();
        assertThat(bilan.minutesReservees()).isEqualTo(60);
        var activite = indicateurs.activite(jour,fin,"B").getFirst();
        assertThat(activite.total()).isEqualTo(planning.agenda(null,201L,301L,jour).size());
        assertThat(activite.statut()).isEqualTo("CONFIRMEE");
        assertThat(indicateurs.demandes(jour,fin).getFirst().intentionsConfirmees()).isOne();
        jdbc.update("insert into immobilisation(vehicule_id,debut,fin,motif) values(301,?,?,'test')",
                debut.plusMinutes(65),debut.plusMinutes(75));
        try {
            var occupation = indicateurs.occupation(debut.plusMinutes(30),debut.plusMinutes(90));
            var voiture = occupation.stream().filter(x -> x.ressource().equals("VEHICULE") && x.identifiant()==301)
                    .findFirst().orElseThrow();
            assertThat(occupation.stream().filter(x -> x.identifiant()==201).findFirst().orElseThrow()
                    .offertes()).isEqualByComparingTo("50");
            assertThat(voiture.reservees()).isEqualByComparingTo("30");
            assertThat(voiture.offertes()).isEqualByComparingTo("50");
            assertThat(voiture.disponibles()).isEqualByComparingTo("20");
            assertThat(voiture.occupationPct()).isEqualByComparingTo("60");
            assertThat(planning.creneau(505).orElseThrow().disponible()).isFalse();
        } finally {
            jdbc.update("delete from immobilisation where motif='test'");
        }
        assertThat(indicateurs.examens(jour,fin)).isEmpty();
    }

    @Test
    void depotsComplementaires() {
        assertThat(roles.duCompte(101)).containsExactly("ELEVE");
        jdbc.update("insert into permission values ('LECTURE_TEST')");
        assertThat(permissions.associer("ELEVE","LECTURE_TEST")).isOne();
        assertThat(permissions.duCompte(101)).contains("LECTURE_TEST");
        assertThat(attente.inscrire(101,501,1)).isOne();
        assertThat(attente.inscrire(101,501,1)).isZero();
        assertThat(attente.inscrits(501)).containsExactly(101L);
        assertThat(synchronisations.enregistrer(101,"op","{}")).isOne();
        assertThat(synchronisations.enregistrer(101,"op","[]")).isZero();
        assertThat(synchronisations.resultat(101,"op")).contains("{}");
        var page = org.springframework.data.domain.PageRequest.of(0,10);
        assertThat(messages.envoyer(101,401,null,101L,"Bonjour")).isOne();
        assertThat(messages.conversation(401,null,101L,page)).hasSize(1);
        assertThat(messages.conversation(102,null,101L,page)).isEmpty();
        assertThat(journal.tracer(401L,"EXPORT",101,"test","127.0.0.1","{}","{}")).isOne();
        assertThat(journal.periode(java.time.Instant.EPOCH,java.time.Instant.now().plusSeconds(60),page)).isNotEmpty();
    }

    private JsonNode lire(String token, String chemin) {
        return client.get().uri(chemin).headers(h -> h.setBearerAuth(token)).retrieve().body(JsonNode.class);
    }

    @Test
    void reaffectationAvecAbsenceEtRevision() {
        String secretariat = connexion("secretaire");
        String moniteur = connexion("moniteur1");
        var debut = planning.creneau(501).orElseThrow().debut();
        long id = reserver("reaffectation").corps().path("id").asLong();
        var offre = Map.of("debut", debut.toString(), "type", "Circuit", "lieu", "Circuit A",
                "moniteurId", 202, "vehiculeId", 301, "dureeMinutes", 60);
        var publication = post(secretariat, "/creneaux?remplacementDe=" + id, offre);
        assertThat(publication.statut()).isEqualTo(201);
        long cible = publication.corps().path("id").asLong();
        var absence = post(moniteur, "/plages", Map.of("debut", debut.toString(),
                "fin", debut.plusHours(2).toString(), "disponible", false, "motif", "Congé"));
        assertThat(absence.statut()).isEqualTo(201);
        long plage = absence.corps().path("plage").path("id").asLong();
        assertThat(post(secretariat, "/plages/" + plage + "/decision", Map.of("accepter", true)).statut()).isEqualTo(200);
        assertThat(choisir(connexion("eleve2"), 505, "absent").statut()).isEqualTo(409);
        assertThat(lire(secretariat, "/lecons/" + id + "/remplacements").get(0).path("id").asLong()).isEqualTo(cible);
        var initial = lire(secretariat,"/lecons?eleveId=101").get(0);
        assertThat(initial.path("id").asLong()).isEqualTo(id);
        assertThat(initial.path("creneauId").asLong()).isEqualTo(501);
        var choix = Map.of("initialId", initial.path("creneauId").asLong(), "creneauId", cible, "motif", "Remplacement");
        assertThat(post(secretariat, "/lecons/" + id + "/reaffectation", choix).statut()).isEqualTo(200);
        var agenda = lire(jeton, "/lecons?statut=CONFIRMEE&moniteurId=202&eleveId=101");
        assertThat(agenda.get(0).path("revision").asLong()).isOne();
        assertThat(agenda.get(0).path("creneauId").asLong()).isEqualTo(cible);
        assertThat(lire(secretariat,"/lecons?eleveId=101").get(0).path("creneauId").asLong()).isEqualTo(cible);
        assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(60);
        assertThat(planning.mouvements(101)).hasSize(1);
    }

    @Test
    void derniereRevisionEtSuiviSurPostgres() {
        String moniteur = connexion("moniteur1");
        String eleve = jeton;
        long id = reserver("suivi").corps().path("id").asLong();
        // La séance de démonstration 700 est utilisée par un autre test. Avancer une séance indépendante.
        var debut = java.time.LocalDateTime.now(java.time.ZoneId.of("Africa/Casablanca")).minusMinutes(15);
        jdbc.update("insert into creneau select 511,?,60,type_lecon,moniteur_id,vehicule_id,lieu,true from creneau where id=501", debut);
        jdbc.update("update reservation set creneau_id=511 where id=?", id);
        String url = "/lecons/" + id + "/";
        var saisie = Map.of("action", "DEMARRAGE", "revision", 1, "dateLocale", debut.plusMinutes(1).toString(),
                "operationId", "demarrage-test");
        var premier = post(moniteur, url + "synchronisation", saisie);
        assertThat(premier.statut()).isEqualTo(200);
        assertThat(premier.corps().path("revision").asLong()).isEqualTo(2);
        assertThat(post(moniteur, url + "synchronisation", saisie).corps().path("dejaAppliquee").asBoolean()).isTrue();
        var code = post(eleve, url + "qr", null).corps().path("code").asString();
        assertThat(post(moniteur, url + "presence", Map.of("code", code)).statut()).isEqualTo(204);
        assertThat(post(moniteur, url + "presence", Map.of("code", code)).statut()).isEqualTo(409);
        assertThat(post(eleve, url + "consentement", Map.of("actif", true)).statut()).isEqualTo(204);
        assertThat(post(moniteur, url + "positions", Map.of("latitude", 33.5, "longitude", -7.6)).statut()).isEqualTo(201);
        assertThat(lire(eleve, url + "trajet").path("points").size()).isOne();
        assertThat(post(moniteur, url + "releves", Map.of("depart", true, "kilometrage", 100, "carburant", 75)).statut()).isEqualTo(200);
        assertThat(post(moniteur, url + "releves", Map.of("depart", false, "kilometrage", 110, "carburant", 70)).statut()).isEqualTo(200);
        assertThat(post(moniteur, url + "fin", null).statut()).isEqualTo(200);
        assertThat(post(moniteur, url + "note-privee", Map.of("texte", "Privé")).statut()).isEqualTo(204);
        assertThat(lire(moniteur, url + "note-privee").path("texte").asString()).isEqualTo("Privé");
        assertThat(post(eleve, url + "avis", Map.of("seance", 5, "moniteur", 4)).statut()).isEqualTo(201);
        assertThat(post(moniteur, url + "evaluations", Map.of("competence", "Freinage", "niveau", 4)).statut()).isEqualTo(201);
        assertThat(lire(eleve, "/lecons").get(0).path("revision").asLong()).isEqualTo(4);
        assertThat(post(eleve, url + "consentement", Map.of("actif", false)).statut()).isEqualTo(204);
        assertThat(trajets.parcours(id)).isEmpty();
    }

    @Test
    void messagerieEtSignalementAvecAlertes() {
        String secretaire = connexion("secretaire");
        String moniteur = connexion("moniteur1");
        long id = reserver("messages").corps().path("id").asLong();
        String url = "/lecons/" + id + "/";
        assertThat(post(jeton, url + "messages", Map.of("texte","Bonjour")).statut()).isEqualTo(204);
        assertThat(lire(moniteur, url + "messages").get(0).path("texte").asString()).isEqualTo("Bonjour");
        var incident = post(moniteur, url + "signalements",
                Map.of("nature", "Voyant", "gravite", "GRAVE", "description", "Freins"));
        assertThat(incident.statut()).isEqualTo(201);
        assertThat(lire(secretaire, "/signalements").get(0).path("vehiculeId").asLong()).isEqualTo(301);
        assertThat(post(secretaire, "/annonces", Map.of("destinataires", List.of(101,102), "message", "Test")).statut()).isEqualTo(204);
        assertThat(lire(jeton, "/moi/notifications").get(0).path("message").asString()).isEqualTo("Test");
        assertThat(lire(secretaire, "/vehicules/disponibles?categorie=B&boite=MANUELLE").size()).isOne();
    }

    @Test
    void liaisonEtSuspensionSansActivationIndue() {
        var u = comptes.inscrireEleve("liaison@demo.test", "Test", comptes.parId(101).orElseThrow().motDePasseHache());
        assertThatThrownBy(() -> comptes.reactiver(u.id())).isInstanceOf(ma.ensmr.edudrive.api.ErreurApi.class);
        comptes.activer(u.id());
        comptes.lierGoogle(u.id(), "sujet-test");
        comptes.lierGoogle(u.id(), "sujet-test");
        assertThat(comptes.parGoogle("sujet-test").orElseThrow().id()).isEqualTo(u.id());
        assertThatThrownBy(() -> comptes.lierGoogle(101, "sujet-test")).isInstanceOf(ma.ensmr.edudrive.api.ErreurApi.class);
        comptes.suspendre(u.id());
        assertThat(comptes.parId(u.id()).orElseThrow().actif()).isFalse();
        assertThatThrownBy(() -> comptes.activer(u.id())).isInstanceOf(ma.ensmr.edudrive.api.ErreurApi.class);
        comptes.reactiver(u.id());
        assertThat(comptes.parId(u.id()).orElseThrow().actif()).isTrue();
    }

    @Test
    void dossierEtPiecesAvecControleDesDroits() {
        String secretaire = connexion("secretaire");
        var profil = Map.of("nom", "Nadia", "telephone", "0612345678", "categorie", "B", "boite", "MANUELLE");
        var inscription = Map.of("profil", profil, "contact", "guichet@demo.test", "modeleId", 1, "motDePasse", motDePasse + "A1!");
        var creation = post(secretaire, "/dossiers", inscription);
        assertThat(creation.statut()).as("%s", creation.corps()).isEqualTo(201);
        long id = creation.corps().path("eleve").path("id").asLong();
        assertThat(creation.corps().path("pieces").size()).isEqualTo(4);
        assertThat(creation.corps().path("forfait").path("soldeMinutes").asInt()).isEqualTo(120);
        assertThat(creation.corps().toString()).doesNotContain("hachage", "motDePasse");
        assertThat(post(secretaire, "/dossiers", inscription).statut()).isEqualTo(409);
        assertThat(post(secretaire, "/dossiers", Map.of("profil", profil, "contact", "annule@demo.test",
                "modeleId", 99999, "motDePasse", motDePasse + "A1!")).statut()).isEqualTo(404);
        assertThat(comptes.parContact("annule@demo.test")).isEmpty();
        String dossier = "/dossiers/" + id;
        var referent = client.put().uri(dossier + "/referent").headers(h -> h.setBearerAuth(secretaire))
                .body(Map.of("moniteurId", 201)).retrieve().body(JsonNode.class);
        assertThat(referent.path("referentId").asLong()).isEqualTo(201L);
        assertThat(lire(secretaire, dossier).path("eleve").path("telephone").asString()).isEqualTo("+212612345678");
        String piece = dossier + "/pieces/IDENTITE";
        var document = new org.springframework.util.LinkedMultiValueMap<String, Object>();
        var headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("fichier","identite.pdf");
        document.add("fichier", new org.springframework.http.HttpEntity<>(
                "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII), headers));
        assertThat(client.put().uri(piece).headers(h -> h.setBearerAuth(secretaire))
                .body(document).retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(204);
        assertThat(client.get().uri(piece).headers(h -> h.setBearerAuth(jeton))
                .exchange((req, res) -> res.getStatusCode().value()).intValue()).isEqualTo(403);
        assertThat(client.get().uri(piece).headers(h -> h.setBearerAuth(secretaire)).retrieve().body(byte[].class))
                .startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        var decision = Map.of("revision", 1, "valider", true);
        assertThat(post(secretaire, piece + "/decision", decision).statut()).isEqualTo(204);
        assertThat(post(secretaire, piece + "/decision", decision).statut()).isEqualTo(409);
        assertThat(lire(secretaire, dossier).path("pieces").toString()).contains("VALIDE");
        assertThat(lire(jeton, "/moi/profil").path("id").asLong()).isEqualTo(101L);
    }

    @Test
    void offreAvecNomEtFiltrageParBoite() {
        assertThat(lire(jeton, "/competences").get(0).path("domaine").asString()).isEqualTo("D1");
        assertThat(lire(jeton, "/creneaux?moniteurId=201").get(0).path("moniteur").asString()).isEqualTo("Amine");
        jdbc.update("update eleve set boite='AUTOMATIQUE' where id=101");
        try {
            assertThat(lire(jeton, "/creneaux").toString()).doesNotContain("\"vehiculeId\":301");
            assertThat(reserver("boite").statut()).isEqualTo(422);
            assertThat(planning.forfait(101).orElseThrow().soldeMinutes()).isEqualTo(120);
        } finally {
            jdbc.update("update eleve set boite=null where id=101");
        }
    }

    @Test
    void qcmPersisteEtCorrectionUnique() throws Exception {
        var demande = Map.of("mode", "EXAMEN", "nombre", 1, "theme", "Signalisation");
        var sujet = post(jeton, "/qcm", demande);
        assertThat(sujet.statut()).isEqualTo(201);
        assertThat(sujet.corps().toString()).doesNotContain("solution", "explication");
        var id = sujet.corps().path("id").asString();
        assertThat(lire(jeton, "/qcm/courant").path("id").asString()).isEqualTo(id);
        assertThat(post(jeton, "/qcm", demande).statut()).isEqualTo(409);
        var copie = Map.of("reponses", Map.of("1", 0));
        String chemin = "/qcm/" + id + "/correction";
        assertThat(post(connexion("eleve2"), chemin, copie).statut()).isEqualTo(404);
        var actions = simultanees(() -> post(jeton, chemin, copie), () -> post(jeton, chemin, copie));
        assertThat(actions).extracting(Reponse::statut).containsExactlyInAnyOrder(200,404);
        assertThat(lire(jeton, "/qcm/historique").get(0).path("score").asInt()).isEqualTo(100);
        assertThat(jdbc.queryForObject("select count(*) from reponse where question_id=1", Integer.class)).isOne();
        assertThat(lire(jeton, "/moi/preparation").path("badges").toString()).contains("QCM_PARFAIT");
    }

    @Test
    void alerteEtBilanSigneLiesALaSeance() throws Exception {
        String moniteur = connexion("moniteur1");
        String secretaire = connexion("secretaire");
        long id = reserver("signature").corps().path("id").asLong();
        String url = "/lecons/" + id + "/";
        var point = Map.of("latitude", 33.5, "longitude", -7.6);
        assertThat(post(moniteur,url+"urgence",point).statut()).isEqualTo(409);
        jdbc.update("update reservation set statut='EN_COURS',debut_reel=localtimestamp-interval '2 minutes' where id=?",id);
        var alerte = post(moniteur,url+"urgence",point);
        assertThat(alerte.statut()).isEqualTo(200);
        assertThat(post(moniteur,url+"urgence",point).corps().path("nouvelle").asBoolean()).isFalse();
        assertThat(lire(secretaire,"/urgences").size()).isOne();
        assertThat(post(secretaire,"/urgences/"+alerte.corps().path("id").asLong()+"/prise-en-charge",null).statut()).isEqualTo(204);
        assertThat(lire(secretaire,"/urgences").size()).isZero();
        assertThat(post(moniteur,url+"fin",null).statut()).isEqualTo(200);
        assertThat(post(moniteur,url+"evaluations",Map.of("competence","Freinage","niveau",4)).statut()).isEqualTo(201);
        var image = new java.awt.image.BufferedImage(100, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var dessin = image.createGraphics();
        dessin.setColor(java.awt.Color.BLACK);
        dessin.drawLine(1,1,90,25);
        dessin.dispose();
        var sortie = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image,"png",sortie);
        String png = java.util.Base64.getEncoder().encodeToString(sortie.toByteArray());
        assertThat(post(jeton,url+"signature",Map.of("revision",2,"pngBase64",png)).statut()).isEqualTo(409);
        var signature = Map.of("revision",3,"pngBase64",png);
        assertThat(post(connexion("eleve2"),url+"signature",signature).statut()).isEqualTo(403);
        var resultat = post(jeton,url+"signature",signature);
        assertThat(resultat.statut()).as("%s", resultat.corps()).isEqualTo(201);
        assertThat(post(moniteur,url+"evaluations",Map.of("competence","Distances","niveau",4)).statut()).isEqualTo(409);
        assertThat(client.get().uri(url+"bilan-signe.pdf").headers(h -> h.setBearerAuth(moniteur)).retrieve().body(byte[].class))
                .startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    @Test
    void exportEtDemandePersonnels() {
        var donnees = lire(jeton,"/moi/donnees");
        assertThat(donnees.path("compte").path("id").asLong()).isEqualTo(101L);
        assertThat(donnees.toString()).doesNotContain("hachage", "refreshToken", "eleve2@demo.test");
        assertThat(post(jeton,"/moi/suppression",Map.of("motDePasse","incorrect")).statut()).isEqualTo(401);
        var demande = post(jeton,"/moi/suppression",Map.of("motDePasse",motDePasse));
        assertThat(demande.statut()).isEqualTo(202);
        assertThat(post(jeton,"/moi/suppression",Map.of("motDePasse",motDePasse)).corps().path("id"))
                .isEqualTo(demande.corps().path("id"));
        assertThat(lire(jeton,"/moi").path("id").asLong()).isEqualTo(101L);
    }

    @Test
    void renouvellementPostgresEtRevocation() throws Exception {
        var session = client.post().uri("/auth/connexion")
                .body(Map.of("contact", "eleve2@demo.test", "motDePasse", motDePasse))
                .retrieve().body(JsonNode.class);
        var corps = Map.of("refreshToken", session.path("refreshToken").asString());
        var reponses = simultanees(() -> post(null,"/auth/renouvellement",corps),
                () -> post(null,"/auth/renouvellement",corps));
        assertThat(reponses).extracting(Reponse::statut).containsExactlyInAnyOrder(200,401);
        var acces = reponses.stream().filter(r -> r.statut()==200).findFirst().orElseThrow().corps().path("accessToken").asString();
        assertThat(post(acces,"/auth/deconnexion",null).statut()).isEqualTo(204);
        assertThat(client.get().uri("/moi").headers(h -> h.setBearerAuth(acces))
                .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(401);
    }

    @Test
    void configurationEtIndicateursAdministrateur() throws Exception {
        var defi = post(null,"/auth/connexion",Map.of("contact","admin@demo.test","motDePasse",motDePasse));
        assertThat(defi.statut()).isEqualTo(202);
        var totp = new com.eatthepath.otp.TimeBasedOneTimePasswordGenerator();
        var cle = new javax.crypto.spec.SecretKeySpec(new org.apache.commons.codec.binary.Base32()
                .decode("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"),totp.getAlgorithm());
        String code = String.format("%06d",totp.generateOneTimePassword(cle,java.time.Instant.now()));
        String admin = post(null,"/auth/totp",Map.of("defiId",defi.corps().path("defiId").asString(),"code",code))
                .corps().path("accessToken").asString();
        assertThat(lire(admin,"/admin/permissions/roles").size()).isEqualTo(9);
        var historique = "/eleves/101/forfait/mouvements";
        String secretaireForfait = connexion("secretaire");
        assertThat(client.get().uri(historique).headers(h -> h.setBearerAuth(admin))
                .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(403);
        String droitForfait = "/admin/permissions/secretariat/FORFAITS";
        try {
            client.put().uri(droitForfait).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("actif",false)).retrieve().toBodilessEntity();
            assertThat(client.get().uri(historique).headers(h -> h.setBearerAuth(secretaireForfait))
                    .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(403);
        } finally {
            client.put().uri(droitForfait).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("actif",true)).retrieve().toBodilessEntity();
        }
        var droitEleve = "/admin/permissions/roles/RESERVATION";
        try {
            client.put().uri(droitEleve).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("actif",false)).retrieve().toBodilessEntity();
            assertThat(reserver("droit-retire").statut()).isEqualTo(403);
        } finally {
            client.put().uri(droitEleve).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("actif",true)).retrieve().toBodilessEntity();
        }
        var horaires = "/admin/horaires-connexion/MONITEUR";
        try {
            var heure = jdbc.queryForObject("select localtime",java.time.LocalTime.class);
            String debut = heure.getHour()<12 ? "16:00" : "05:00";
            String fin = heure.getHour()<12 ? "17:00" : "06:00";
            client.put().uri(horaires).headers(h -> h.setBearerAuth(admin))
                    .body(Map.of("debut",debut,"fin",fin)).retrieve().toBodilessEntity();
            connexion("moniteur1");
            assertThat(lire(admin,"/admin/audit?auteur=201&action=CONNEXION_HORS_HORAIRES").size()).isOne();
        } finally {
            client.delete().uri(horaires).headers(h -> h.setBearerAuth(admin)).retrieve().toBodilessEntity();
        }
        var motif = Map.of("motif","Vérification de l’audit");
        assertThat(post(jeton,"/admin/comptes/102/suspension",motif).statut()).isEqualTo(403);
        assertThat(post(admin,"/admin/comptes/102/suspension",motif).statut()).isEqualTo(204);
        try {
            var audit = lire(admin,"/admin/audit?auteur=402&action=MODIFICATION_UTILISATEUR").get(0);
            assertThat(audit.path("cible").asLong()).isEqualTo(102);
            assertThat(audit.path("ip").asString()).isEqualTo("127.0.0.1");
            assertThat(json.readTree(audit.path("avant").asString()).path("actif").asBoolean()).isTrue();
            assertThat(json.readTree(audit.path("apres").asString()).path("actif").asBoolean()).isFalse();
            assertThat(audit.toString()).doesNotContain("hachage","motDePasse",motDePasse);
        } finally {
            assertThat(post(admin,"/admin/comptes/102/reactivation",motif).statut()).isEqualTo(204);
        }
        client.put().uri("/admin/ecole").headers(h -> h.setBearerAuth(admin))
                .body(Map.of("nom","Ecole","adresse","Casa","horaires",Map.of("lundi","09-17")))
                .retrieve().toBodilessEntity();
        assertThat(lire(admin,"/admin/ecole").path("horaires").path("lundi").asString()).isEqualTo("09-17");
        client.put().uri("/admin/delai-reservation").headers(h -> h.setBearerAuth(admin))
                .body(Map.of("jours",2)).retrieve().toBodilessEntity();
        assertThat(lire(admin,"/admin/delai-reservation").path("jours").asInt()).isEqualTo(2);
        jdbc.update("delete from parametre where cle='delai_reservation'");
        var pdf = client.get().uri("/statistiques/rapport.pdf?periode=MOIS&date=2027-01-01")
                .headers(h -> h.setBearerAuth(admin)).retrieve().body(byte[].class);
        assertThat(pdf).startsWith("%PDF".getBytes());
        var incident = post(connexion("moniteur2"),"/lecons/700/signalements",
                Map.of("nature","Pneus","gravite","MOYENNE","description","Usure"));
        assertThat(incident.statut()).isEqualTo(201);
        long incidentId = incident.corps().path("id").asLong();
        var photo = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",photo);
        var fichier = new org.springframework.util.LinkedMultiValueMap<String, Object>();
        var entetes = new org.springframework.http.HttpHeaders();
        entetes.setContentType(org.springframework.http.MediaType.IMAGE_PNG);
        entetes.setContentDispositionFormData("fichier","incident.png");
        fichier.add("fichier",new org.springframework.http.HttpEntity<>(photo.toByteArray(),entetes));
        String chemin = "/signalements/"+incidentId+"/photo";
        client.put().uri(chemin).headers(h -> h.setBearerAuth(connexion("moniteur2")))
                .body(fichier).retrieve().toBodilessEntity();
        assertThat(client.get().uri(chemin).headers(h -> h.setBearerAuth(admin)).retrieve().body(byte[].class))
                .isEqualTo(photo.toByteArray());
        assertThat(client.get().uri(chemin).headers(h -> h.setBearerAuth(jeton))
                .exchange((req,res) -> res.getStatusCode().value()).intValue()).isEqualTo(403);
        String reparations = "/admin/vehicules/302/reparations";
        assertThat(post(admin,reparations,Map.of("signalementId",incidentId,"description","Remplacement")).statut())
                .isEqualTo(201);
        assertThat(lire(admin,reparations).get(0).path("description").asString()).isEqualTo("Remplacement");
        try {
            assertThat(post(admin,"/vehicules/302/echeances",Map.of("nature","PNEUS","kmLimite",500)).statut())
                    .isEqualTo(200);
            assertThat(planning.notifications(402)).anyMatch(n -> n.message().contains("Entretien à prévoir"));
        } finally {
            jdbc.update("DELETE FROM entretien WHERE vehicule_id=302 AND nature='PNEUS'");
        }
        var type = Map.of("nom","Perfectionnement", "categorie","B","durees",List.of(30,60));
        assertThat(post(jeton,"/admin/types-lecon",type).statut()).isEqualTo(403);
        assertThat(post(admin,"/admin/types-lecon",type).statut()).isEqualTo(201);
        assertThat(post(admin,"/admin/vehicules",Map.of("immatriculation","TEST-001","categorie","B",
                "boite","MANUELLE","kilometrage",0)).statut()).isEqualTo(201);
        assertThat(post(admin,"/admin/forfaits/modeles",Map.of("nom","Formation","minutes",1500,
                "examensBlancs",2,"jours",240)).statut()).isEqualTo(201);
        assertThat(planning.forfait(101).orElseThrow().minutesInitiales()).isEqualTo(120);
        assertThat(post(admin,"/admin/competences",Map.of("nom","Créneau","domaine","D4")).statut()).isEqualTo(201);
        assertThat(lire(jeton,"/competences").toString()).contains("Créneau");
        assertThat(lire(admin,"/admin/comptes").toString()).doesNotContain("hachage");
        assertThat(lire(admin,"/admin/comptes/101/roles").get(0).asString()).isEqualTo("ELEVE");
        var jour = planning.creneau(501).orElseThrow().debut().toLocalDate();
        assertThat(reserver("statistiques").statut()).isEqualTo(201);
        var stats = lire(admin,"/statistiques/detail?debut="+jour+"&fin="+jour);
        assertThat(stats.path("bilan").path("minutesReservees").asInt()).isEqualTo(60);
        assertThat(stats.path("bilan").path("lecons").asInt()).isOne();
        assertThat(lire(admin,"/admin/qcm/questions").size()).isGreaterThanOrEqualTo(2);
        var droit = "/admin/permissions/secretariat/ANNONCE";
        String secretariat = connexion("secretaire");
        var annonce = Map.of("destinataires",List.of(101),"message","Test");
        try {
            client.put().uri(droit).headers(h -> h.setBearerAuth(admin)).body(Map.of("actif",false)).retrieve().toBodilessEntity();
            assertThat(post(secretariat,"/annonces",annonce).statut()).isEqualTo(403);
        } finally {
            client.put().uri(droit).headers(h -> h.setBearerAuth(admin)).body(Map.of("actif",true)).retrieve().toBodilessEntity();
        }
        assertThat(post(secretariat,"/annonces",annonce).statut()).isEqualTo(204);
        var meteo = Map.of("latitude",33.5,"longitude",-7.6);
        assertThat(client.put().uri("/admin/meteo").headers(h -> h.setBearerAuth(admin)).body(meteo)
                .retrieve().body(JsonNode.class).path("latitude").asDouble()).isEqualTo(33.5);
    }

    @Test
    void rappelsPiecesEtFluxDuPlanning() throws Exception {
        var date = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Casablanca"));
        transaction.executeWithoutResult(status -> {
            planning.verrouiller();
            planning.rappelerPieces(date,7);
            planning.rappelerPieces(date,7);
        });
        assertThat(planning.notifications(101)).hasSize(4);
        var requete = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:"+port+"/moi/flux"))
                .header("Authorization","Bearer "+jeton).header("Accept","text/event-stream").GET().build();
        try (var http = java.net.http.HttpClient.newHttpClient();
             var flux = http.send(requete, java.net.http.HttpResponse.BodyHandlers.ofLines()).body()) {
            var lignes = flux.iterator();
            assertThat(lignes.next()).isEqualTo("event:actualiser");
            assertThat(reserver("flux").statut()).isEqualTo(201);
            try (var pool = Executors.newSingleThreadExecutor()) {
                var evenement = pool.submit(() -> {
                    while (lignes.hasNext()) {
                        String ligne = lignes.next();
                        if (ligne.startsWith("event:")) return ligne;
                    }
                    return "";
                });
                assertThat(evenement.get(10,TimeUnit.SECONDS)).isEqualTo("event:planning");
            }
        }
    }

    @Test
    void preferencesEtFilePushParCompte() {
        var appareil = post(jeton,"/moi/appareils",Map.of("jeton","jeton-test-appareil"));
        assertThat(appareil.statut()).isEqualTo(200);
        assertThat(post(connexion("eleve2"),"/moi/appareils",Map.of("jeton","jeton-test-appareil")).statut()).isEqualTo(409);
        String id = appareil.corps().path("id").asString();
        try {
            planning.alerter(101,"TEST-PUSH","Test");
            var notification = lire(jeton,"/moi/notifications").get(0);
            assertThat(notification.path("lue").asBoolean()).isFalse();
            assertThat(jdbc.queryForObject("select count(*) from envoi_push where appareil_id=?",
                    Integer.class,UUID.fromString(id))).isOne();
            String route = "/moi/notifications/" + notification.path("id").asLong() + "/lecture";
            assertThat(post(connexion("eleve2"),route,null).statut()).isEqualTo(404);
            assertThat(post(jeton,route,null).statut()).isEqualTo(204);
            assertThat(lire(jeton,"/moi/notifications").get(0).path("lue").asBoolean()).isTrue();
            client.put().uri("/moi/preferences").headers(h -> h.setBearerAuth(jeton))
                    .body(Map.of("push",false)).retrieve().toBodilessEntity();
            planning.alerter(101,"TEST-PUSH-2","Test");
            assertThat(jdbc.queryForObject("select count(*) from envoi_push where appareil_id=?",
                    Integer.class,UUID.fromString(id))).isZero();
        } finally {
            jdbc.update("delete from preference where utilisateur_id=101");
            client.delete().uri("/moi/appareils/"+id).headers(h -> h.setBearerAuth(jeton)).retrieve().toBodilessEntity();
        }
    }

    @Test
    void relanceSansDoublonEtVerificationDuDossier() {
        planning.alerter(101,"DOSSIER-IDENTITE-0-MANQUANTE","Dossier incomplet");
        planning.alerter(102,"SOLDE","Forfait");
        jdbc.update("update alerte set cree_le=now()-interval '2 days'");
        relances.envoyer();
        relances.envoyer();
        var envoi = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage.class);
        org.mockito.Mockito.verify(mail).send(envoi.capture());
        assertThat(envoi.getValue().getTo()).containsExactly("eleve1@demo.test");
        assertThat(envoi.getValue().getText()).contains("dossier").doesNotContain("forfait");
    }

    @Test
    void gpsSousConsentement() {
        var id = reserver("gps").corps().path("id").asLong();
        jdbc.update("insert into suivi(lecon_id) values (?)",id);
        erreurSql("23514","insert into position_gps values (?,now(),1,1)",id);
        jdbc.update("update reservation set statut='EN_COURS',debut_reel=localtimestamp-interval '2 minutes' where id=?",id);
        erreurSql("23514","insert into position_gps values (?,now(),1,1)",id);
        jdbc.update("update suivi set consentement=now()-interval '1 minute' where lecon_id=?",id);
        var instant = jdbc.queryForObject("select now()", java.time.OffsetDateTime.class).toInstant();
        assertThat(trajets.ajouter(id,instant,33.5,-7.6)).isOne();
        assertThat(trajets.parcours(id)).hasSize(1);
        jdbc.update("update suivi set retrait=now() where lecon_id=?",id);
        assertThat(trajets.parcours(id)).isEmpty();
        erreurSql("23514","insert into position_gps values (?,now(),1,1)",id);
    }
}
