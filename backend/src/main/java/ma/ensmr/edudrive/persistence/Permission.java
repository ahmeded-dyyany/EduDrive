package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Permission {
    @Id String nom;

    protected Permission() {}
}
