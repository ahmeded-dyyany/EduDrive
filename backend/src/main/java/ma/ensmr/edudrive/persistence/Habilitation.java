package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Habilitation {
    @Embeddable
    public record Cle(Long moniteurId, String categorie) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categorie", insertable = false, updatable = false)
    CategoriePermis categorieReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "moniteurId", insertable = false, updatable = false)
    Moniteur moniteur;

    protected Habilitation() {}
}
