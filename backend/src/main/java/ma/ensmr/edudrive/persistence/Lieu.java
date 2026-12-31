package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Lieu {
    @Id String nom;
    Long ecoleId;
    Integer capacite;
    String adresse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ecoleId", insertable = false, updatable = false)
    AutoEcole ecole;

    protected Lieu() {}
}
