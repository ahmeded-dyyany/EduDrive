package ma.ensmr.edudrive.auth;

import ma.ensmr.edudrive.api.ErreurApi;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@Repository
@Profile("postgres")
class SessionsPostgres {
    private final JdbcClient jdbc;

    SessionsPostgres(JdbcClient jdbc) { this.jdbc = jdbc; }

    boolean active(String session, long id, Instant maintenant) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM session_compte WHERE id=? AND utilisateur_id=?
                AND revoquee_le IS NULL AND expiration>?)
                """).params(UUID.fromString(session), id, maintenant.atOffset(ZoneOffset.UTC)).query(Boolean.class).single();
    }

    void ouvrir(String session, long id, String renouvellement, Instant expiration) {
        jdbc.sql("INSERT INTO session_compte (id,utilisateur_id,empreinte,expiration) VALUES (?,?,?,?)")
                .params(UUID.fromString(session), id, renouvellement, expiration.atOffset(ZoneOffset.UTC)).update();
        jdbc.sql("INSERT INTO audit (auteur_id,action,cible) VALUES (?,'CONNEXION',?)").params(id,id).update();
    }

    void renouveler(String session, String ancien, String nouveau, Instant expiration) {
        int lignes = jdbc.sql("""
                UPDATE session_compte SET empreinte=?, expiration=?
                WHERE id=? AND empreinte=? AND revoquee_le IS NULL AND expiration>now()
                """).params(nouveau, expiration.atOffset(ZoneOffset.UTC), UUID.fromString(session), ancien).update();
        if (lignes != 1) throw ErreurApi.authentification();
    }

    void fermer(String session) {
        jdbc.sql("UPDATE session_compte SET revoquee_le=now() WHERE id=? AND revoquee_le IS NULL")
                .param(UUID.fromString(session)).update();
    }

    void revoquer(long id) {
        jdbc.sql("UPDATE session_compte SET revoquee_le=now() WHERE utilisateur_id=? AND revoquee_le IS NULL")
                .param(id).update();
    }
}
