package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Profile("postgres")
public interface SuiviPedagogique extends Repository<Evaluation, Long> {
    record Niveau(String domaine, String competence, int niveau, LocalDateTime date) {}

    @Query("""
            select c.domaine, c.nom, e.niveau, e.evalueLe
            from Evaluation e join e.competence c
            where e.lecon.forfait.eleveId = :eleve order by e.evalueLe, c.nom
            """)
    List<Niveau> livret(long eleve);

    @Query("select e from Examen e where e.eleve.id = :eleve order by e.debut desc")
    List<Examen> examens(long eleve);

    @Query("select q from Question q where q.theme = :theme and q.difficulte = :difficulte order by q.id")
    List<Question> questions(String theme, int difficulte);

    @Query("""
            select d from Document d where d.eleve.id = :eleve
            and (d.statut in ('MANQUANT','EXPIRE') or d.expiration <= :date)
            """)
    List<Document> piecesARevoir(long eleve, LocalDate date);
}
