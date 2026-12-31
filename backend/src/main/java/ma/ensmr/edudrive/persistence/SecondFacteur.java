package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class SecondFacteur {
    @Id Long utilisateurId;
    String referenceCoffre;
    Instant activeLe;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected SecondFacteur() {}
}
