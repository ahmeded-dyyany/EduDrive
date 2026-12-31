package ma.ensmr.edudrive.persistence;

import org.springframework.context.annotation.Profile;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Profile("postgres")
public interface Messagerie extends Repository<Message, Long> {
    @Query("""
            select m from Message m where (m.auteurId=:compte or m.destinataireId=:compte)
              and (m.leconId=:lecon or m.dossierId=:dossier) order by m.envoi,m.id
            """)
    List<Message> conversation(long compte, Long lecon, Long dossier, Pageable page);

    @Modifying @Transactional
    @Query(value="""
            insert into message(auteur_id,destinataire_id,lecon_id,dossier_id,texte)
            values (:auteur,:destinataire,:lecon,:dossier,:texte)
            """, nativeQuery=true)
    int envoyer(long auteur, long destinataire, Long lecon, Long dossier, String texte);
}
