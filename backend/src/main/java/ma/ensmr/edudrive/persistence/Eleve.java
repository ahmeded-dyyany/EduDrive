package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Eleve {
    @Id Long id;
    @OneToOne @MapsId @JoinColumn(name = "id") Utilisateur utilisateur;
    @ManyToOne Moniteur referent;
    java.time.LocalDate inscritLe;
    String categorie;
    protected Eleve() {}
}
