package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Suivi {
    @Id Long leconId;
    Instant consentement;
    Instant retrait;
    Integer kmDepart;
    Integer kmFin;
    Integer carburantDepart;
    Integer carburantFin;
    Instant presence;
    String signatureRef;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Reservation lecon;

    protected Suivi() {}
}
