package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.net.InetAddress;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Audit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long auteurId;
    String action;
    Long cible;
    Instant instant;
    String motif;
    @JdbcTypeCode(SqlTypes.INET) InetAddress ip;
    @JdbcTypeCode(SqlTypes.JSON) String avant;
    @JdbcTypeCode(SqlTypes.JSON) String apres;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "auteurId", insertable = false, updatable = false)
    Utilisateur auteur;

    protected Audit() {}
}
