package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class UtilisateurRole {
    @Embeddable
    public record Cle(Long utilisateurId, String role) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role", insertable = false, updatable = false)
    Role roleReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected UtilisateurRole() {}
}
