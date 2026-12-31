package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class Verification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long utilisateurId;
    String usageCode;
    String empreinte;
    Instant expiration;
    Instant utiliseLe;
    Integer essais;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected Verification() {}
}
