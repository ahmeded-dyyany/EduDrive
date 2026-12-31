package ma.ensmr.edudrive.planning;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@Profile("p1 & !postgres")
class PlanningH2 extends PlanningJdbc {
    PlanningH2(JdbcClient jdbc) {
        super(jdbc);
    }

    @Override
    protected String table(String nom) { return "p1_" + nom; }

    @Override
    protected String disponibilite() { return "v.disponible"; }

    public void verrouiller() {
        // La transaction garde cette ligne jusqu'au commit ou au rollback.
        jdbc.sql("SELECT id FROM p1_verrou WHERE id = 1 FOR UPDATE").query(Integer.class).single();
    }
}
