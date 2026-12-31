package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class IdentiteExterne {
    @Embeddable
    public record Cle(String fournisseur, String sujet) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    Long utilisateurId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected IdentiteExterne() {}
}
