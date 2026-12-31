package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDate;
import java.util.List;

@Profile("postgres")
public interface Flotte extends Repository<Vehicule, Long> {
    @Query("""
            select e from Entretien e where e.effectueLe is null
            and (e.echeance <= :date or e.prochainKm <= e.vehicule.kilometrage)
            order by e.echeance, e.id
            """)
    List<Entretien> echeances(LocalDate date);

    @Query("select i from Incident i where i.vehicule.id = :id order by i.signaleLe desc")
    List<Incident> incidents(long id);
}
