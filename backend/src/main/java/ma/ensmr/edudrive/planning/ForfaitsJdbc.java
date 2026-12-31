package ma.ensmr.edudrive.planning;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static ma.ensmr.edudrive.planning.Planning.*;

final class ForfaitsJdbc {
    private final Function<String, JdbcClient.StatementSpec> requete;

    ForfaitsJdbc(Function<String, JdbcClient.StatementSpec> requete) {
        this.requete = requete;
    }

    public List<Modele> modeles() {
        return requete.apply("SELECT * FROM edu_modele ORDER BY id").query(Modele.class).list();
    }

    public void attribuer(Forfait f) {
        requete.apply("INSERT INTO edu_forfait (eleve_id, solde, fin_validite, minutes_initiales, examens_blancs) VALUES (?, ?, ?, ?, ?)")
                .params(f.eleveId(), f.soldeMinutes(), f.finValidite(), f.minutesInitiales(), f.examensBlancs()).update();
    }

    public void prolonger(long eleveId, java.time.LocalDate fin) {
        requete.apply("UPDATE edu_forfait SET fin_validite = ? WHERE eleve_id = ?").params(fin, eleveId).update();
    }

    public void ajuster(long eleveId, int minutes, String nature, long auteur, String motif) {
        requete.apply("INSERT INTO edu_mouvement (eleve_id, nature, minutes, auteur_id, motif) VALUES (?, ?, ?, ?, ?)")
                .params(eleveId, nature, minutes, auteur, motif).update();
        if (minutes != 0) modifierSolde(eleveId, minutes);
    }

    public void autoriser(Derogation d) {
        requete.apply("""
                INSERT INTO edu_derogation (eleve_id, operation_id, creneau_id, manque_minutes, secretaire_id, motif)
                VALUES (?, ?, ?, ?, ?, ?)
                """).params(d.eleveId(), d.operationId(), d.creneauId(), d.manqueMinutes(), d.secretaireId(), d.motif()).update();
    }

    public Optional<Derogation> derogation(long eleveId, String operationId) {
        return requete.apply("SELECT * FROM edu_derogation WHERE eleve_id=? AND operation_id=?")
                .params(eleveId, operationId).query(Derogation.class).optional();
    }

    public void mouvement(long eleveId, long leconId, String nature, int minutes) {
        requete.apply("INSERT INTO edu_mouvement (eleve_id, lecon_id, nature, minutes) VALUES (?, ?, ?, ?)")
                .params(eleveId, leconId, nature, minutes).update();
        modifierSolde(eleveId, minutes);
    }

    private void modifierSolde(long eleveId, int minutes) {
        requete.apply("UPDATE edu_forfait SET solde = solde + ? WHERE eleve_id = ?")
                .params(minutes, eleveId).update();
    }

    public List<Mouvement> mouvements(long eleveId) {
        return requete.apply("""
                SELECT lecon_id, nature, minutes, date_mouvement, auteur_id, motif
                FROM edu_mouvement WHERE eleve_id = ? ORDER BY id DESC
                """).param(eleveId).query(Mouvement.class).list();
    }
}
