package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class AutoEcole {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    String nom;
    String adresse;
    @JdbcTypeCode(SqlTypes.JSON) String horaires;

    protected AutoEcole() {}
}
