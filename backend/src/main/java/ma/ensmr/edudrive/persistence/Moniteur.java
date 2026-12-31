package ma.ensmr.edudrive.persistence;

import jakarta.persistence.*;

@Entity
public class Moniteur {
    @Id Long id;
    @OneToOne @MapsId @JoinColumn(name = "id") Utilisateur utilisateur;
    protected Moniteur() {}
}
