package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import ma.ensmr.edudrive.planning.Planning;
import java.time.LocalDateTime;

@Entity
public class Modification {
    @Id Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "lecon_id") Reservation lecon;
    @ManyToOne(optional = false) Utilisateur auteur;
    @ManyToOne(optional = false) Creneau initial;
    @ManyToOne(optional = false) Creneau cible;
    @ManyToOne Utilisateur decideur;
    String motif;
    @Enumerated(EnumType.STRING) Planning.Decision statut;
    String reponse;
    LocalDateTime creeLe;
    protected Modification() {}
}
