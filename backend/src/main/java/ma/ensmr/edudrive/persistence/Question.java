package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Question {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    String theme;
    int difficulte;
    String enonce;
    String imageRef;
    @JdbcTypeCode(SqlTypes.JSON) String choix;
    @JdbcTypeCode(SqlTypes.JSON) String correction;
    String explication;
    protected Question() {}
}
