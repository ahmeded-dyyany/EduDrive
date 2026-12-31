package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Profile("postgres")
public interface Roles extends Repository<Role, String> {
    @Query("select r.id.role from UtilisateurRole r where r.id.utilisateurId=:compte order by r.id.role")
    List<String> duCompte(long compte);

    @Modifying @Transactional
    @Query(value="insert into utilisateur_role values (:compte,:role) on conflict do nothing", nativeQuery=true)
    int associer(long compte, String role);
}
