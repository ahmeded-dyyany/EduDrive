package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Profile("postgres")
public interface Permissions extends Repository<Permission, String> {
    @Query("select count(p)>0 from PermissionRole p where p.id.role=:role and p.id.permission=:droit")
    boolean autorise(String role, String droit);

    @Modifying @Transactional
    @Query(value="delete from permission_role where role=:role and permission=:droit",nativeQuery=true)
    int retirer(String role, String droit);

    @Query("""
            select distinct p.id.permission from PermissionRole p join UtilisateurRole r on r.id.role=p.id.role
            where r.id.utilisateurId=:compte order by p.id.permission
            """)
    List<String> duCompte(long compte);

    @Modifying @Transactional
    @Query(value="insert into permission_role values (:role,:droit) on conflict do nothing", nativeQuery=true)
    int associer(String role, String droit);
}
