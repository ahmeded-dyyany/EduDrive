package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class Entretien {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @ManyToOne(optional = false) Vehicule vehicule;
    String nature;
    LocalDate effectueLe;
    LocalDate echeance;
    Integer prochainKm;
    String detail;
    protected Entretien() {}
}
