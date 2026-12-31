package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Modele {
    @Id Long id;
    String nom;
    int minutes;
    int examensBlancs;
    int jours;
    int version;
    protected Modele() {}
}
