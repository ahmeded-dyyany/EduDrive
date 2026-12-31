package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Synchronisation {
    @Embeddable
    public record Cle(Long utilisateurId, String operationId) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    @JdbcTypeCode(SqlTypes.JSON) String resultat;
    Instant traiteLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected Synchronisation() {}
}
