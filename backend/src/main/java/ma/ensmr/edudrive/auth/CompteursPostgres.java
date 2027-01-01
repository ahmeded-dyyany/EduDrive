package ma.ensmr.edudrive.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("postgres")
class CompteursPostgres {
    private final JdbcClient jdbc;

    CompteursPostgres(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public boolean compter(String action, String identifiant, int limite) {
        jdbc.sql("DELETE FROM limite_auth WHERE fin<=now()").update();
        int nombre = jdbc.sql("""
                INSERT INTO limite_auth(action,identifiant,fin,nombre)
                VALUES (?, ?, now()+interval '5 minutes',1)
                ON CONFLICT(action,identifiant) DO UPDATE SET nombre=limite_auth.nombre+1
                RETURNING nombre
                """).params(action,identifiant).query(Integer.class).single();
        if (nombre==limite+1) {
            jdbc.sql("INSERT INTO audit(action,cible,motif,ip) VALUES ('BLOCAGE_TEMPORAIRE',0,?,?::inet)")
                    .param(action).param(ma.ensmr.edudrive.persistence.ContexteAudit.ip()).update();
        }
        return nombre<=limite;
    }

    void effacer(String action, String identifiant) {
        jdbc.sql("DELETE FROM limite_auth WHERE action=? AND identifiant=?").params(action,identifiant).update();
    }
}
