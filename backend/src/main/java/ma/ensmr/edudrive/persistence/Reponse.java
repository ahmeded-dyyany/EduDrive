package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Reponse {
    @Embeddable
    public record Cle(Long examenId, Long questionId) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    @JdbcTypeCode(SqlTypes.JSON) String choix;
    Boolean correcte;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "examenId", insertable = false, updatable = false)
    Examen examen;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "questionId", insertable = false, updatable = false)
    Question question;

    protected Reponse() {}
}
