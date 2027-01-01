package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.time.Instant;

@Profile("postgres")
public interface Trajets extends Repository<PositionGps, PositionGps.Cle> {
    record Point(Instant instant, double latitude, double longitude) {}

    @Query("""
            select p.id.instant,p.latitude,p.longitude from PositionGps p join p.lecon s
            where p.id.leconId=:lecon and p.id.instant>=s.consentement and s.retrait is null
            order by p.id.instant
            """)
    List<Point> parcours(long lecon);

    @Modifying @Transactional
    @Query(value="insert into position_gps values (:lecon,:instant,:latitude,:longitude)", nativeQuery=true)
    int ajouter(long lecon, Instant instant, double latitude, double longitude);
}
