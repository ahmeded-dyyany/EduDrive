package ma.ensmr.edudrive.lecon;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeconRepository extends JpaRepository<Lecon, Long> {
    List<Lecon> findAllByOrderByDebutAsc();
}
