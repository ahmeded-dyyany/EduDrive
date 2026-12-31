package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Evaluation {
    @Id Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "lecon_id") Reservation lecon;
    @ManyToOne(optional = false) @JoinColumn(name = "competence") Competence competence;
    int niveau;
    String commentaire;
    LocalDateTime evalueLe;
    protected Evaluation() {}
}
