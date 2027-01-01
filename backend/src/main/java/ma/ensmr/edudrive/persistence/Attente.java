package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Attente {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long eleveId;
    Long creneauId;
    Instant inscritLe;
    Integer priorite;
    Instant offreJusqua;

    public ma.ensmr.edudrive.planning.Planning.Attente vue() {
        return new ma.ensmr.edudrive.planning.Planning.Attente(id,eleveId,creneauId);
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "creneauId", insertable = false, updatable = false)
    Creneau creneau;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "eleveId", insertable = false, updatable = false)
    Eleve eleve;

    protected Attente() {}
}
