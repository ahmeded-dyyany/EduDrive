package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class DemandeDonnees {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long utilisateurId;
    String action;
    Instant demandeeLe;
    Instant traiteeLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected DemandeDonnees() {}
}
