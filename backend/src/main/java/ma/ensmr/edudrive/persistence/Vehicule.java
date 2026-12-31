package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Vehicule {
    @Id Long id;
    String immatriculation;
    String marque;
    String modele;
    String boite;
    String categorie;
    Integer kilometrage;
    String etat;
    boolean disponible;
    protected Vehicule() {}
}
