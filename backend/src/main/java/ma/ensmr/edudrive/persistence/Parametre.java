package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import java.time.LocalDate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Parametre {
    @Id String cle;
    @JdbcTypeCode(SqlTypes.JSON) String valeur;
    LocalDate effet;

    protected Parametre() {}
}
