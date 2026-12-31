package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Competence {
    @Id String nom;
    String domaine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "domaine", insertable = false, updatable = false)
    Domaine referentiel;
    protected Competence() {}
}
