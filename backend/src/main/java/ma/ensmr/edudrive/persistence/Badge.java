package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class Badge {
    @Embeddable
    public record Cle(Long eleveId, String code) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    LocalDate obtenuLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eleveId", insertable = false, updatable = false)
    Eleve eleve;

    protected Badge() {}
}
