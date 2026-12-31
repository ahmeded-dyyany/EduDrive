package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Incident {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @ManyToOne(optional = false) Vehicule vehicule;
    @ManyToOne(optional = false) Utilisateur auteur;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    String photos;
    String description;
    boolean grave;
    String statut;
    Instant signaleLe;
    protected Incident() {}
}
