package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import ma.ensmr.edudrive.planning.Planning;
import java.time.LocalDateTime;

@Entity
public class Creneau {
    @Id Long id;
    LocalDateTime debut;
    int dureeMinutes;
    String typeLecon;
    String lieu;
    boolean valide;
    @ManyToOne(optional = false) Moniteur moniteur;
    @ManyToOne(optional = false) Vehicule vehicule;
    protected Creneau() {}

    Planning.Creneau vue() {
        return new Planning.Creneau(id, debut, dureeMinutes, typeLecon, moniteur.id,
                vehicule.id, lieu, valide && vehicule.disponible);
    }
}
