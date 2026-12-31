package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Mouvement {
    @Id Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "eleve_id") Forfait forfait;
    @ManyToOne @JoinColumn(name = "lecon_id") Reservation lecon;
    @ManyToOne Utilisateur auteur;
    String nature;
    String motif;
    int minutes;
    LocalDateTime dateMouvement;
    protected Mouvement() {}
}
