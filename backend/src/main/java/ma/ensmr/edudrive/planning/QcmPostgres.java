package ma.ensmr.edudrive.planning;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static ma.ensmr.edudrive.planning.ExamensService.*;

@Repository
@Profile("postgres")
class QcmPostgres {
    private final JdbcClient jdbc;
    private final ObjectMapper json;

    QcmPostgres(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    void verrouiller(long eleve) {
        jdbc.sql("SELECT id FROM eleve WHERE id = ? FOR UPDATE").param(eleve).query(Long.class).single();
    }

    Corrige ajouter(Corrige c) {
        var q = c.question();
        long id = jdbc.sql("""
                INSERT INTO question (theme,difficulte,enonce,choix,correction,explication,image_ref)
                VALUES (?,?,?,?::jsonb,?::jsonb,?,?) RETURNING id
                """).param(q.theme()).param(q.difficulte()).param(q.enonce())
                .param(json.writeValueAsString(q.choix())).param(json.writeValueAsString(List.of(c.solution())))
                .param(c.explication()).param(q.image()).query(Long.class).single();
        return new Corrige(new Question(id, q.theme(), q.difficulte(), q.enonce(), q.choix(), q.image()),
                c.solution(), c.explication());
    }

    List<Corrige> banque() {
        return jdbc.sql("""
                SELECT id,theme,difficulte,enonce,choix,correction,explication,image_ref
                FROM question WHERE active ORDER BY id
                """).query((rs, i) -> {
            var choix = Arrays.asList(json.readValue(rs.getString("choix"), String[].class));
            var question = new Question(rs.getLong("id"), rs.getString("theme"), rs.getInt("difficulte"),
                    rs.getString("enonce"), choix, rs.getString("image_ref"));
            int solution = json.readValue(rs.getString("correction"), int[].class)[0];
            return new Corrige(question, solution, rs.getString("explication"));
        }).list();
    }

    <T> T parametre(String cle, Class<T> type) {
        return json.readValue(jdbc.sql("SELECT valeur::text FROM parametre WHERE cle = ?")
                .param(cle).query(String.class).single(), type);
    }

    void regler(String cle, Object valeur) {
        jdbc.sql("UPDATE parametre SET valeur = ?::jsonb WHERE cle = ?")
                .params(json.writeValueAsString(valeur), cle).update();
    }

    void commencer(Tentative t, Instant debut) {
        var s = t.sujet();
        long examen = jdbc.sql("""
                INSERT INTO examen (eleve_id,nature,debut,seuil)
                VALUES (?,'CODE',? AT TIME ZONE 'Africa/Casablanca',?) RETURNING id
                """).params(t.eleve(), debut.atOffset(ZoneOffset.UTC), s.seuil()).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO qcm (id,examen_id,mode,echeance,sujet,corrige)
                VALUES (?,?,?,?,?::jsonb,?::jsonb)
                """).params(s.id(), examen, s.mode().name(), s.echeance().atOffset(ZoneOffset.UTC),
                json.writeValueAsString(s), json.writeValueAsString(t.corriges())).update();
    }

    Optional<Tentative> tentative(long eleve, UUID id, Instant maintenant) {
        return jdbc.sql("""
                SELECT q.sujet, q.corrige FROM qcm q JOIN examen e ON e.id = q.examen_id
                WHERE e.eleve_id = :eleve AND q.termine_le IS NULL
                AND (CAST(:id AS uuid) = q.id OR (CAST(:id AS uuid) IS NULL AND q.echeance > :maintenant))
                ORDER BY e.id DESC LIMIT 1
                """).param("eleve", eleve).param("id", id).param("maintenant", maintenant.atOffset(ZoneOffset.UTC))
                .query((rs, i) -> new Tentative(eleve, json.readValue(rs.getString("sujet"), Sujet.class),
                        List.of(json.readValue(rs.getString("corrige"), Corrige[].class)))).optional();
    }

    void terminer(Resultat r) {
        long examen = jdbc.sql("UPDATE qcm SET termine_le = ? WHERE id = ? AND termine_le IS NULL RETURNING examen_id")
                .params(r.date().atOffset(ZoneOffset.UTC), r.id()).query(Long.class).single();
        jdbc.sql("UPDATE examen SET score = ?, admis = ? WHERE id = ?").params(r.score(), r.reussi(), examen).update();
        for (var c : r.corrections()) {
            jdbc.sql("INSERT INTO reponse (examen_id,question_id,choix,correcte) VALUES (?,?,?::jsonb,?)")
                    .param(examen).param(c.corrige().question().id())
                    .param(c.reponse() == null ? null : c.reponse().toString()).param(c.juste()).update();
        }
    }

    List<Resultat> historique(long eleve) {
        return jdbc.sql("""
                SELECT q.id, q.mode, q.termine_le, q.corrige, e.score, e.admis,
                    (SELECT jsonb_object_agg(question_id, choix) FROM reponse WHERE examen_id = e.id) AS choix
                FROM qcm q JOIN examen e ON e.id = q.examen_id
                WHERE e.eleve_id = ? AND q.termine_le IS NOT NULL ORDER BY q.termine_le, e.id
                """).param(eleve).query((rs, i) -> {
            var choix = json.readTree(rs.getString("choix"));
            var corrections = Arrays.stream(json.readValue(rs.getString("corrige"), Corrige[].class)).map(c -> {
                var valeur = choix.path(Long.toString(c.question().id()));
                Integer reponse = valeur.isNull() ? null : valeur.asInt();
                return new Correction(c, reponse, reponse != null && reponse == c.solution());
            }).toList();
            return new Resultat(rs.getObject("id", UUID.class), Mode.valueOf(rs.getString("mode")),
                    rs.getObject("termine_le", OffsetDateTime.class).toInstant(), rs.getInt("score"),
                    rs.getBoolean("admis"), corrections);
        }).list();
    }
}
