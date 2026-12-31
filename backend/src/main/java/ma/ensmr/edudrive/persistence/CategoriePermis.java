package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class CategoriePermis {
    @Id String nom;

    protected CategoriePermis() {}
}
