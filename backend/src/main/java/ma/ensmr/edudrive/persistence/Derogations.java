package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.Optional;

@Profile("postgres")
public interface Derogations extends Repository<Derogation, Derogation.Cle> {
    Optional<Derogation> findById(Derogation.Cle id);
    List<Derogation> findBySecretaireIdOrderByDateDecisionDesc(long secretaireId);
}
