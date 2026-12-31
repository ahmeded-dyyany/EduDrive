package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Preference {
    @Embeddable
    public record Cle(Long utilisateurId, String canal) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;
    Boolean active;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "utilisateurId", insertable = false, updatable = false)
    Utilisateur utilisateur;

    protected Preference() {}
}
