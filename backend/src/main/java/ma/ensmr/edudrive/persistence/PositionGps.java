package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class PositionGps {
    @Embeddable
    public record Cle(Long leconId, Instant instant) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    Double latitude;
    Double longitude;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Suivi lecon;

    protected PositionGps() {}
}
