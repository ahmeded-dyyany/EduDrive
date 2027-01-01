package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Profile("postgres")
public interface ListeAttente extends Repository<Attente, Long> {
    @Query("select a from Attente a where a.creneauId=:id order by a.id")
    List<Attente> file(long id);

    @Query("select a.eleveId from Attente a where a.creneauId=:id order by a.priorite desc,a.inscritLe,a.id")
    List<Long> inscrits(long id);

    @Modifying @Transactional
    @Query(value="""
            insert into attente(eleve_id,creneau_id,priorite) values (:eleve,:creneau,:priorite)
            on conflict (eleve_id,creneau_id) do nothing
            """, nativeQuery=true)
    int inscrire(long eleve, long creneau, int priorite);
}
