package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class Notification {
    @Id Long id;
    @ManyToOne(optional = false) Utilisateur destinataire;
    @ManyToOne @JoinColumn(name = "lecon_id") Reservation lecon;
    String message;
    LocalDateTime dateEnvoi;
    protected Notification() {}
}
