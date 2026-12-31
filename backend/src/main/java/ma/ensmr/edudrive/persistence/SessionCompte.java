package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
public class SessionCompte {
    @Id UUID id;
    Long utilisateurId;
    String empreinte;
    Instant expiration;
    Instant revoqueeLe;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected SessionCompte() {}
}
