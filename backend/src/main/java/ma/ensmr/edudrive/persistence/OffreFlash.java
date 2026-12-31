package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class OffreFlash {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long attenteId;
    Instant echeance;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attenteId", insertable = false, updatable = false)
    Attente attente;

    protected OffreFlash() {}
}
