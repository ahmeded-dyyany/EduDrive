package ma.ensmr.edudrive.persistence;

import ma.ensmr.edudrive.planning.Planning;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Profile("postgres")
public interface Reservations extends Repository<Reservation, Long> {
    @Query("""
            select r from Reservation r
            join fetch r.creneau c join fetch c.moniteur join fetch c.vehicule
            join fetch r.origine join fetch r.forfait
            where (:eleve is null or r.forfait.eleveId = :eleve)
              and (:moniteur is null or r.moniteurId = :moniteur)
              and (:vehicule is null or r.vehiculeId = :vehicule)
              and r.debut >= :debut and r.debut < :fin
            order by r.debut, r.id
            """)
    List<Reservation> chercher(Long eleve, Long moniteur, Long vehicule, LocalDateTime debut, LocalDateTime fin);

    default List<Planning.Lecon> agenda(Long eleve, Long moniteur, Long vehicule, LocalDateTime debut, LocalDateTime fin) {
        return chercher(eleve, moniteur, vehicule, debut, fin).stream().map(Reservation::vue).toList();
    }

    record Total(Planning.Statut statut, long nombre) {}

    @Query("""
            select r.statut, count(r) from Reservation r
            where r.debut >= :debut and r.debut < :fin group by r.statut
            """)
    List<Total> totaux(LocalDateTime debut, LocalDateTime fin);
}
