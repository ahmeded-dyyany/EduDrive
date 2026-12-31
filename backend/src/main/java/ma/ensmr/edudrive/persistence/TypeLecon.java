package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class TypeLecon {
    @Id String nom;
    String categorie;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categorie", insertable = false, updatable = false)
    CategoriePermis categorieReference;

    protected TypeLecon() {}
}
