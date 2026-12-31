package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Immobilisation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @ManyToOne(optional = false) Vehicule vehicule;
    LocalDateTime debut;
    LocalDateTime fin;
    String motif;
    protected Immobilisation() {}
}
