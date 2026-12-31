package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.time.Instant;

@Profile("postgres")
public interface JournalAudit extends Repository<Audit, Long> {
    @Query("select a from Audit a where a.instant>=:du and a.instant<:au order by a.instant desc,a.id desc")
    List<Audit> periode(Instant du, Instant au, Pageable page);

    @Modifying @Transactional
    @Query(value="""
            insert into audit(auteur_id,action,cible,motif,ip,avant,apres)
            values (:auteur,:action,:cible,:motif,cast(:ip as inet),cast(:avant as jsonb),cast(:apres as jsonb))
            """, nativeQuery=true)
    int tracer(Long auteur, String action, long cible, String motif, String ip, String avant, String apres);
}
