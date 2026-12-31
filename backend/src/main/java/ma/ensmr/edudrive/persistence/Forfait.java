package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class Forfait {
    @Id Long eleveId;
    @OneToOne @MapsId @JoinColumn(name = "eleve_id") Eleve eleve;
    @ManyToOne Modele modele;
    int solde;
    LocalDate finValidite;
    int minutesInitiales;
    int examensBlancs;
    protected Forfait() {}
}
