package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Derogation {
    @Embeddable
    public record Cle(Long eleveId, String operationId) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    Long creneauId;
    Integer manqueMinutes;
    Long secretaireId;
    String motif;
    LocalDateTime dateDecision;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creneauId", insertable = false, updatable = false)
    Creneau creneau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eleveId", insertable = false, updatable = false)
    Forfait forfait;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "secretaireId", insertable = false, updatable = false)
    Utilisateur secretaire;

    protected Derogation() {}
}
