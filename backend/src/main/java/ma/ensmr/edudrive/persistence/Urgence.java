package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Urgence {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long leconId;
    Instant instant;
    Instant pointGps;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Reservation lecon;

    protected Urgence() {}
}
