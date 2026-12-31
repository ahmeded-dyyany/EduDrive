package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Role {
    @Id String nom;

    protected Role() {}
}
