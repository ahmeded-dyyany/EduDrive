package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class DureeAutorisee {
    @Embeddable
    public record Cle(String typeLecon, Integer minutes) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "typeLecon", insertable = false, updatable = false)
    TypeLecon typeLeconReference;

    protected DureeAutorisee() {}
}
