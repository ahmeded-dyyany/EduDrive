package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class Document {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @ManyToOne(optional = false) Eleve eleve;
    @ManyToOne @JoinColumn(name = "lecon_id") Reservation lecon;
    String nature;
    String statut;
    String referenceStockage;
    LocalDate expiration;
    protected Document() {}
}
