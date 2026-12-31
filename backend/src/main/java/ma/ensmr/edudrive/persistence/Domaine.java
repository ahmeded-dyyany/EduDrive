package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Domaine {
    @Id String code;
    String intitule;

    protected Domaine() {}
}
