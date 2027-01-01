package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Profile("postgres")
public interface Synchronisations extends Repository<Synchronisation, Synchronisation.Cle> {
    @Query(value="""
            SELECT (resultat->>'leconId')::bigint, (resultat->>'revision')::bigint, resultat->>'contenu'
            FROM synchronisation WHERE utilisateur_id=:compte AND operation_id=:operation
            AND resultat->>'contenu' IS NOT NULL
            """,nativeQuery=true)
    Optional<ma.ensmr.edudrive.planning.Planning.Operation> operation(long compte, String operation);

    @Query(value="""
            select cast(resultat as text) from synchronisation
            where utilisateur_id=:compte and operation_id=:operation
            """, nativeQuery=true)
    Optional<String> resultat(long compte, String operation);

    @Modifying @Transactional
    @Query(value="""
            insert into synchronisation(utilisateur_id,operation_id,resultat)
            values (:compte,:operation,cast(:resultat as jsonb)) on conflict do nothing
            """, nativeQuery=true)
    int enregistrer(long compte, String operation, String resultat);
}
