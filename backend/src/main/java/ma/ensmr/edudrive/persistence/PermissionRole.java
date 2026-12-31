package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class PermissionRole {
    @Embeddable
    public record Cle(String role, String permission) implements java.io.Serializable {}

    @EmbeddedId
    Cle id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "permission", insertable = false, updatable = false)
    Permission permissionReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role", insertable = false, updatable = false)
    Role roleReference;

    protected PermissionRole() {}
}
