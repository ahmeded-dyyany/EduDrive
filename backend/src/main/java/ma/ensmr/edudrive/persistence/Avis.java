package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Avis {
    @Id Long leconId;
    Integer note;
    String commentaire;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Reservation lecon;

    protected Avis() {}
}
