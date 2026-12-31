package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Examen {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @ManyToOne(optional = false) Eleve eleve;
    @ManyToOne Moniteur moniteur;
    String nature;
    LocalDateTime debut;
    Integer dureeMinutes;
    Integer seuil;
    Integer score;
    Boolean admis;
    String observations;
    String fautes;
    protected Examen() {}
}
