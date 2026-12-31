package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Signalement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long leconId;
    Long auteurId;
    String objet;
    String statut;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteurId", insertable = false, updatable = false)
    Utilisateur auteur;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leconId", insertable = false, updatable = false)
    Reservation lecon;

    protected Signalement() {}
}
